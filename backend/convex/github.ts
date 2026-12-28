// SPDX-License-Identifier: GPL-3.0-or-later
import { v } from "convex/values";
import { internal } from "./_generated/api";
import { type ActionCtx, internalAction } from "./_generated/server";

/**
 * The bridge to a private repository, where the messages are read and answered as issues. It needs two variables of the
 * deployment: GITHUB_REPO ("owner/name") and GITHUB_TOKEN, a fine-grained token that may write that repository's issues.
 * Without them the messages stay here, in the dashboard.
 */
async function github(method: string, path: string, body?: unknown): Promise<any | null> {
  const { GITHUB_REPO: repo, GITHUB_TOKEN: token } = process.env;
  if (!repo || !token) return null;
  const reply = await fetch(`https://api.github.com/repos/${repo}/${path}`, {
    method,
    headers: { Authorization: `Bearer ${token}`, Accept: "application/vnd.github+json", "User-Agent": "sheaf-feedback", "X-GitHub-Api-Version": "2022-11-28" },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (reply.status === 404 && method === "DELETE") return {};
  if (!reply.ok) throw new Error(`GitHub answered ${reply.status}`);
  return reply.status === 204 ? {} : await reply.json();
}

/** Every line quoted, so nothing in it is a command, a heading or the end of the quote; and nobody is called by an @. */
export const quoted = (text: string) =>
  text.replace(/\r/g, "").replace(/@(?=\w)/g, "@\u200b").split("\n").map((line) => `> ${line}`).join("\n");

const WAITS = [1, 5, 30, 120, 720];

/** Tries [work] now, and later if it fails: a minute, then five, up to half a day. */
async function trying(ctx: ActionCtx, tries: number, again: (after: number) => Promise<unknown>, work: () => Promise<void>) {
  try {
    await work();
  } catch (e) {
    console.error(String(e));
    if (tries < WAITS.length) await again(WAITS[tries] * 60 * 1000);
  }
}

export const open = internalAction({
  args: { id: v.id("threads"), tries: v.number() },
  handler: (ctx, { id, tries }): Promise<void> =>
    trying(ctx, tries, (after) => ctx.scheduler.runAfter(after, internal.github.open, { id, tries: tries + 1 }), async () => {
      const thread = await ctx.runQuery(internal.feedback.forIssue, { id });
      if (thread === null || thread.issue !== undefined) return;
      const first = thread.text.split("\n").find((line) => line.trim() !== "")?.trim() ?? "";
      const parts = [
        thread.text ? quoted(thread.text) : "_No words._",
        thread.about && `**About:** \`${thread.about.replace(/`/g, "'")}\``,
        thread.pictureUrl && `![The screen](${thread.pictureUrl})`,
        Object.entries(thread.app).map(([name, value]) => `- ${name}: \`${value.replace(/`/g, "'")}\``).join("\n"),
        "<sub>Answer with a comment that begins with `/reply`. The labels seen, planned, done and declined, and closing the issue, are shown in the app.</sub>",
      ];
      const issue = await github("POST", "issues", {
        title: `${thread.kind}: ${first.slice(0, 80) || thread.about || "no words"}`.replace(/@(?=\w)/g, "@\u200b"),
        body: parts.filter(Boolean).join("\n\n"),
        labels: [thread.kind.toLowerCase()],
      });
      if (issue === null) return;
      const kept = await ctx.runMutation(internal.feedback.becameIssue, { id, issue: issue.number });
      if (!kept) await ctx.scheduler.runAfter(0, internal.github.forget, { issue: issue.number, comments: [], tries: 0 });
    }),
});

export const comment = internalAction({
  args: { id: v.id("replies"), tries: v.number() },
  handler: (ctx, { id, tries }): Promise<void> =>
    trying(ctx, tries, (after) => ctx.scheduler.runAfter(after, internal.github.comment, { id, tries: tries + 1 }), async () => {
      if (!process.env.GITHUB_REPO || !process.env.GITHUB_TOKEN) return;
      const reply = await ctx.runQuery(internal.feedback.forComment, { id });
      if (reply === null || reply.comment !== undefined) return;
      // The issue itself may still be on its way.
      if (reply.issue === undefined) throw new Error("no issue yet");
      const made = await github("POST", `issues/${reply.issue}/comments`, { body: `They wrote:\n\n${quoted(reply.text)}` });
      if (made === null) return;
      if (!(await ctx.runMutation(internal.feedback.becameComment, { id, comment: made.id }))) await github("DELETE", `issues/comments/${made.id}`);
    }),
});

/** The person deleted their message: its words go from the repository too. GitHub lets nobody but its site delete an issue. */
export const forget = internalAction({
  args: { issue: v.number(), comments: v.array(v.number()), tries: v.number() },
  handler: (ctx, { issue, comments, tries }): Promise<void> =>
    trying(ctx, tries, (after) => ctx.scheduler.runAfter(after, internal.github.forget, { issue, comments, tries: tries + 1 }), async () => {
      for (const id of comments) await github("DELETE", `issues/comments/${id}`);
      await github("PATCH", `issues/${issue}`, { title: "Deleted by whoever wrote it", body: "Deleted by whoever wrote it. The edit history of this text can still show it: delete the issue to be rid of that.", state: "closed", state_reason: "not_planned" });
    }),
});
