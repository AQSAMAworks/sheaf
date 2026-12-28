// SPDX-License-Identifier: GPL-3.0-or-later
import { httpRouter } from "convex/server";
import { internal } from "./_generated/api";
import { type ActionCtx, httpAction } from "./_generated/server";

// What the app sends (core/service, FeedbackKeeper.kt). Anyone can call this, so everything in it is checked.

const MOST_TEXT = 5_000;
const MOST_BODY = 64 * 1024;
const MOST_PICTURE = 1_500_000;
const ID = /^[0-9a-f]{32}$/;
const KEY = /^[0-9a-f]{64}$/;
const KINDS = ["Problem", "Request", "Opinion", "Thanks"] as const;
type Kind = (typeof KINDS)[number];

const say = (status: number, body: unknown = {}) => new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

const hex = (bytes: ArrayBuffer) => Array.from(new Uint8Array(bytes), (b) => b.toString(16).padStart(2, "0")).join("");
export const hash = async (text: string) => hex(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text)));

const isId = (it: unknown): it is string => typeof it === "string" && ID.test(it);
const isKey = (it: unknown): it is string => typeof it === "string" && KEY.test(it);
const isText = (it: unknown, most = MOST_TEXT): it is string => typeof it === "string" && it.length <= most;

/** The bytes of a request, or null when there are more than [most]: what it says of its size is not to be trusted. */
async function bytes(request: Request, most: number): Promise<Uint8Array | null> {
  if (Number(request.headers.get("Content-Length") ?? 0) > most) return null;
  const all = new Uint8Array(await request.arrayBuffer());
  return all.length > most ? null : all;
}

const http = httpRouter();

function take(path: string, handle: (ctx: ActionCtx, body: Record<string, unknown>) => Promise<Response>) {
  http.route({
    path,
    method: "POST",
    handler: httpAction(async (ctx, request) => {
      const raw = await bytes(request, MOST_BODY);
      if (raw === null) return say(413);
      let body: unknown;
      try {
        body = JSON.parse(new TextDecoder().decode(raw));
      } catch {
        return say(400);
      }
      return typeof body === "object" && body !== null && !Array.isArray(body) ? await handle(ctx, body as Record<string, unknown>) : say(400);
    }),
  });
}

http.route({
  path: "/v1/picture",
  method: "POST",
  handler: httpAction(async (ctx, request) => {
    const thread = request.headers.get("X-Sheaf-Thread");
    const key = request.headers.get("X-Sheaf-Key");
    if (!isId(thread) || !isKey(key)) return say(400);
    const picture = await bytes(request, MOST_PICTURE);
    if (picture === null) return say(413);
    // A JPEG, and nothing that only calls itself one.
    if (picture[0] !== 0xff || picture[1] !== 0xd8 || picture[2] !== 0xff) return say(415);
    if (!(await ctx.runMutation(internal.feedback.mayAddPicture, {}))) return say(429);
    const file = await ctx.storage.store(new Blob([picture as BlobPart], { type: "image/jpeg" }));
    await ctx.runMutation(internal.feedback.addPicture, { thread, keyHash: await hash(key), file });
    return say(200, { picture: file });
  }),
});

take("/v1/send", async (ctx, { id, key, kind, text, about, picture, app }) => {
  if (!isId(id) || !isKey(key) || !KINDS.includes(kind as Kind) || !isText(text)) return say(400);
  if (about != null && !isText(about, 80)) return say(400);
  if (picture != null && !isText(picture, 80)) return say(400);
  const facts = Object.entries(typeof app === "object" && app !== null ? app : {});
  if (facts.length > 12 || facts.some(([name, value]) => !/^[\x20-\x7e]{1,40}$/.test(name) || !isText(value, 400))) return say(400);
  const done = await ctx.runMutation(internal.feedback.send, {
    thread: id,
    keyHash: await hash(key),
    kind: kind as Kind,
    text,
    about: about ?? undefined,
    picture: picture ?? undefined,
    app: Object.fromEntries(facts),
  });
  return say({ ok: 200, taken: 409, busy: 429 }[done]);
});

take("/v1/add", async (ctx, { id, key, reply, text }) => {
  if (!isId(id) || !isKey(key) || !isId(reply) || !isText(text) || text.trim() === "") return say(400);
  const done = await ctx.runMutation(internal.feedback.add, { thread: id, keyHash: await hash(key), reply, text });
  return say({ ok: 200, unknown: 404, busy: 429 }[done]);
});

take("/v1/look", async (ctx, { threads }) => {
  if (!Array.isArray(threads) || threads.length > 50 || threads.some((t) => !isId(t?.id) || !isKey(t?.key))) return say(400);
  const known = await Promise.all(threads.map(async (t) => ({ thread: t.id as string, keyHash: await hash(t.key) })));
  return say(200, { threads: await ctx.runQuery(internal.feedback.look, { threads: known }) });
});

take("/v1/delete", async (ctx, { id, key }) => {
  if (!isId(id) || !isKey(key)) return say(400);
  return say((await ctx.runMutation(internal.feedback.remove, { thread: id, keyHash: await hash(key) })) ? 200 : 404);
});

// What GitHub tells of the private repository. GITHUB_WEBHOOK_SECRET is the one typed into the webhook's page there.

async function fromGitHub(raw: Uint8Array, signature: string | null): Promise<boolean> {
  const secret = process.env.GITHUB_WEBHOOK_SECRET;
  if (!secret || !signature?.startsWith("sha256=")) return false;
  const sent = signature.slice(7).match(/^[0-9a-f]{64}$/)?.[0].match(/../g)?.map((b) => parseInt(b, 16));
  if (!sent) return false;
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["verify"]);
  return await crypto.subtle.verify("HMAC", key, new Uint8Array(sent), raw as BufferSource);
}

const LABELS: Record<string, "Seen" | "Planned" | "Done" | "Declined"> = { seen: "Seen", planned: "Planned", done: "Done", declined: "Declined" };

http.route({
  path: "/github",
  method: "POST",
  handler: httpAction(async (ctx, request) => {
    const raw = await bytes(request, 1024 * 1024);
    if (raw === null || !(await fromGitHub(raw, request.headers.get("X-Hub-Signature-256")))) return say(401);
    const told = JSON.parse(new TextDecoder().decode(raw));
    if (told.repository?.full_name?.toLowerCase() !== process.env.GITHUB_REPO?.toLowerCase()) return say(200);
    const issue = told.issue?.number;
    if (typeof issue !== "number") return say(200);
    const event = request.headers.get("X-GitHub-Event");
    if (event === "issue_comment" && told.action === "created") {
      const words = /^\/reply\s+([\s\S]+)$/.exec(told.comment.body.trim())?.[1].trim();
      if (words && ["OWNER", "MEMBER", "COLLABORATOR"].includes(told.comment.author_association)) {
        await ctx.runMutation(internal.feedback.answered, { issue, comment: told.comment.id, text: words.slice(0, MOST_TEXT) });
      }
    } else if (event === "issues" && told.action === "labeled") {
      const status = LABELS[told.label?.name?.toLowerCase()];
      if (status) await ctx.runMutation(internal.feedback.moved, { issue, status });
    } else if (event === "issues" && told.action === "closed") {
      await ctx.runMutation(internal.feedback.moved, { issue, status: told.issue.state_reason === "not_planned" ? "Declined" : "Done" });
    }
    return say(200);
  }),
});

export default http;
