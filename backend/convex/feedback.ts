// SPDX-License-Identifier: GPL-3.0-or-later
import { v } from "convex/values";
import { internal } from "./_generated/api";
import type { Doc, Id } from "./_generated/dataModel";
import { internalMutation, internalQuery, type MutationCtx, type QueryCtx } from "./_generated/server";
import { kind, status } from "./schema";

const HOUR = 60 * 60 * 1000;

/** The most of each that is taken in an hour, from everyone together: a flood fills neither the database nor the repository. */
const MOST: Record<string, number> = { send: 120, picture: 120 };
const MOST_REPLIES_AN_HOUR = 20;
const MOST_REPLIES = 200;

async function within(ctx: MutationCtx, what: string, most: number): Promise<boolean> {
  const hour = Math.floor(Date.now() / HOUR);
  const row = await ctx.db.query("counts").withIndex("by_what", (q) => q.eq("what", what).eq("hour", hour)).unique();
  if (row === null) {
    await ctx.db.insert("counts", { what, hour, times: 1 });
    return true;
  }
  if (row.times >= most) return false;
  await ctx.db.patch(row._id, { times: row.times + 1 });
  return true;
}

const find = (ctx: QueryCtx, thread: string) => ctx.db.query("threads").withIndex("by_thread", (q) => q.eq("thread", thread)).unique();

/** The thread, for whoever has its key. Without it, it is as if there were none. */
async function owned(ctx: QueryCtx, thread: string, keyHash: string): Promise<Doc<"threads"> | null> {
  const found = await find(ctx, thread);
  return found?.keyHash === keyHash ? found : null;
}

export const mayAddPicture = internalMutation({
  args: {},
  handler: (ctx) => within(ctx, "picture", MOST.picture),
});

export const addPicture = internalMutation({
  args: { thread: v.string(), keyHash: v.string(), file: v.id("_storage") },
  handler: async (ctx, args) => {
    // Sent again because the answer didn't arrive: the last one counts.
    for (const old of await ctx.db.query("pictures").withIndex("by_thread", (q) => q.eq("thread", args.thread)).collect()) {
      if (old.keyHash !== args.keyHash) continue;
      await ctx.storage.delete(old.file);
      await ctx.db.delete(old._id);
    }
    await ctx.db.insert("pictures", args);
  },
});

export const send = internalMutation({
  args: {
    thread: v.string(),
    keyHash: v.string(),
    kind,
    text: v.string(),
    about: v.optional(v.string()),
    picture: v.optional(v.string()),
    app: v.record(v.string(), v.string()),
  },
  handler: async (ctx, { picture, ...args }): Promise<"ok" | "taken" | "busy"> => {
    const before = await find(ctx, args.thread);
    if (before !== null) return before.keyHash === args.keyHash ? "ok" : "taken";
    if (!(await within(ctx, "send", MOST.send))) return "busy";
    const brought = (await ctx.db.query("pictures").withIndex("by_thread", (q) => q.eq("thread", args.thread)).collect())
      .find((p) => p.keyHash === args.keyHash && p.file === picture);
    if (brought) await ctx.db.delete(brought._id);
    const id = await ctx.db.insert("threads", { ...args, picture: brought?.file, status: "Sent" });
    await ctx.scheduler.runAfter(0, internal.github.open, { id, tries: 0 });
    return "ok";
  },
});

export const add = internalMutation({
  args: { thread: v.string(), keyHash: v.string(), reply: v.string(), text: v.string() },
  handler: async (ctx, args): Promise<"ok" | "unknown" | "busy"> => {
    const thread = await owned(ctx, args.thread, args.keyHash);
    if (thread === null) return "unknown";
    const replies = await ctx.db.query("replies").withIndex("by_thread", (q) => q.eq("of", thread._id)).collect();
    if (replies.some((r) => r.reply === args.reply)) return "ok";
    if (replies.length >= MOST_REPLIES || !(await within(ctx, `add ${thread._id}`, MOST_REPLIES_AN_HOUR))) return "busy";
    const id = await ctx.db.insert("replies", { of: thread._id, reply: args.reply, text: args.text, mine: true });
    await ctx.scheduler.runAfter(0, internal.github.comment, { id, tries: 0 });
    return "ok";
  },
});

export const look = internalQuery({
  args: { threads: v.array(v.object({ thread: v.string(), keyHash: v.string() })) },
  handler: async (ctx, args) => {
    const told = [];
    for (const { thread, keyHash } of args.threads) {
      const found = await owned(ctx, thread, keyHash);
      if (found === null) continue;
      const replies = await ctx.db.query("replies").withIndex("by_thread", (q) => q.eq("of", found._id)).collect();
      told.push({
        id: thread,
        status: found.status,
        replies: replies.map((r) => ({ id: r.reply, text: r.text, at: Math.floor(r._creationTime), mine: r.mine })),
      });
    }
    return told;
  },
});

/** Deletes a thread with all that belongs to it, here and in the repository. */
export const remove = internalMutation({
  args: { thread: v.string(), keyHash: v.string() },
  handler: async (ctx, args): Promise<boolean> => {
    const thread = await owned(ctx, args.thread, args.keyHash);
    if (thread === null) return false;
    const comments: number[] = [];
    for (const reply of await ctx.db.query("replies").withIndex("by_thread", (q) => q.eq("of", thread._id)).collect()) {
      if (reply.comment !== undefined) comments.push(reply.comment);
      await ctx.db.delete(reply._id);
    }
    if (thread.picture) await ctx.storage.delete(thread.picture);
    await ctx.db.delete(thread._id);
    if (thread.issue !== undefined) await ctx.scheduler.runAfter(0, internal.github.forget, { issue: thread.issue, comments, tries: 0 });
    return true;
  },
});

// What the bridge to the repository reads and writes.

export const forIssue = internalQuery({
  args: { id: v.id("threads") },
  handler: async (ctx, { id }) => {
    const thread = await ctx.db.get(id);
    return thread && { ...thread, pictureUrl: thread.picture ? await ctx.storage.getUrl(thread.picture) : null };
  },
});

export const becameIssue = internalMutation({
  args: { id: v.id("threads"), issue: v.number() },
  handler: async (ctx, { id, issue }): Promise<boolean> => {
    // Deleted while it was being opened.
    if ((await ctx.db.get(id)) === null) return false;
    await ctx.db.patch(id, { issue });
    return true;
  },
});

export const forComment = internalQuery({
  args: { id: v.id("replies") },
  handler: async (ctx, { id }) => {
    const reply = await ctx.db.get(id);
    const thread = reply && (await ctx.db.get(reply.of));
    return reply && thread ? { text: reply.text, comment: reply.comment, issue: thread.issue } : null;
  },
});

export const becameComment = internalMutation({
  args: { id: v.id("replies"), comment: v.number() },
  handler: async (ctx, { id, comment }): Promise<boolean> => {
    if ((await ctx.db.get(id)) === null) return false;
    await ctx.db.patch(id, { comment });
    return true;
  },
});

export const answered = internalMutation({
  args: { issue: v.number(), comment: v.number(), text: v.string() },
  handler: async (ctx, { issue, comment, text }) => {
    const thread = await ctx.db.query("threads").withIndex("by_issue", (q) => q.eq("issue", issue)).unique();
    if (thread === null) return;
    // GitHub may tell of the same comment twice.
    if (await ctx.db.query("replies").withIndex("by_comment", (q) => q.eq("comment", comment)).first()) return;
    await ctx.db.insert("replies", { of: thread._id, reply: `c${comment}`, text, mine: false, comment });
    if (thread.status === "Sent") await ctx.db.patch(thread._id, { status: "Seen" });
  },
});

export const moved = internalMutation({
  args: { issue: v.number(), status },
  handler: async (ctx, { issue, status }) => {
    const thread = await ctx.db.query("threads").withIndex("by_issue", (q) => q.eq("issue", issue)).unique();
    if (thread !== null) await ctx.db.patch(thread._id, { status });
  },
});

/** Pictures whose message never came, and the counts of hours long gone. */
export const tidy = internalMutation({
  args: {},
  handler: async (ctx) => {
    const day = Date.now() - 24 * HOUR;
    for (const p of await ctx.db.query("pictures").withIndex("by_creation_time", (q) => q.lt("_creationTime", day)).take(200)) {
      await ctx.storage.delete(p.file as Id<"_storage">);
      await ctx.db.delete(p._id);
    }
    for (const c of await ctx.db.query("counts").withIndex("by_creation_time", (q) => q.lt("_creationTime", day)).take(500)) await ctx.db.delete(c._id);
  },
});
