// SPDX-License-Identifier: GPL-3.0-or-later
import { convexTest } from "convex-test";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import schema from "../convex/schema";

const modules = import.meta.glob("../convex/**/*.*s");
const id = "a".repeat(32);
const key = "b".repeat(64);
const jpeg = new Uint8Array([0xff, 0xd8, 0xff, 1, 2, 3]);

let asked: { method: string; path: string; body: any }[];
let number = 40;
let down = false;

beforeEach(() => {
  vi.useFakeTimers();
  asked = [];
  down = false;
  vi.stubEnv("GITHUB_REPO", "someone/feedback");
  vi.stubEnv("GITHUB_TOKEN", "test");
  vi.stubEnv("GITHUB_WEBHOOK_SECRET", "secret");
  vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
    if (down) return new Response("", { status: 502 });
    asked.push({ method: init.method!, path: new URL(url).pathname.replace("/repos/someone/feedback/", ""), body: init.body ? JSON.parse(init.body as string) : undefined });
    if (init.method === "DELETE") return new Response(null, { status: 204 });
    return new Response(JSON.stringify({ number: ++number, id: 1000 + number }), { status: 201 });
  });
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

function start() {
  const t = convexTest(schema, modules);
  const post = async (path: string, body: unknown) => t.fetch(path, { method: "POST", body: JSON.stringify(body) });
  const settle = () => t.finishAllScheduledFunctions(vi.runAllTimers);
  const look = async (k = key) => (await (await post("/v1/look", { threads: [{ id, key: k }] })).json()).threads;
  const github = async (event: string, body: object, secret = "secret") => {
    const raw = new TextEncoder().encode(JSON.stringify({ repository: { full_name: "someone/feedback" }, ...body }));
    const k = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
    const sign = Array.from(new Uint8Array(await crypto.subtle.sign("HMAC", k, raw)), (b) => b.toString(16).padStart(2, "0")).join("");
    return t.fetch("/github", { method: "POST", body: raw, headers: { "X-GitHub-Event": event, "X-Hub-Signature-256": `sha256=${sign}` } });
  };
  return { t, post, settle, look, github };
}

const message = { id, key, kind: "Problem", text: "It closed\n/reply @someone look", app: { Sheaf: "0.1.0" } };

test("a message becomes an issue, once, with its words quoted", async () => {
  const { t, post, settle, look } = start();
  const picture = await t.fetch("/v1/picture", { method: "POST", body: jpeg, headers: { "X-Sheaf-Thread": id, "X-Sheaf-Key": key } });
  expect(picture.status).toBe(200);
  const sent = { ...message, picture: (await picture.json()).picture };
  expect((await post("/v1/send", sent)).status).toBe(200);
  expect((await post("/v1/send", sent)).status).toBe(200);
  await settle();
  expect(asked.map((a) => [a.method, a.path])).toEqual([["POST", "issues"]]);
  expect(asked[0].body.title).toBe("Problem: It closed");
  expect(asked[0].body.body).toContain("> /reply @\u200bsomeone look");
  expect(asked[0].body.body).toContain("![The screen](");
  expect(await look()).toEqual([{ id, status: "Sent", replies: [] }]);
});

test("nobody reads, adds to or deletes a thread without its key", async () => {
  const { post, look } = start();
  await post("/v1/send", message);
  const other = "c".repeat(64);
  expect(await look(other)).toEqual([]);
  expect((await post("/v1/send", { ...message, key: other })).status).toBe(409);
  expect((await post("/v1/add", { id, key: other, reply: "d".repeat(32), text: "x" })).status).toBe(404);
  expect((await post("/v1/delete", { id, key: other })).status).toBe(404);
  expect(await look()).toHaveLength(1);
});

test("an answer comes back, and what becomes of it", async () => {
  const { post, settle, look, github } = start();
  await post("/v1/send", message);
  await settle();
  const issue = { number };
  const comment = { id: 7, body: "/reply Fixed in the next beta.", author_association: "OWNER" };
  expect((await github("issue_comment", { action: "created", issue, comment }, "wrong")).status).toBe(401);
  expect((await look())[0].replies).toEqual([]);
  await github("issue_comment", { action: "created", issue, comment });
  await github("issue_comment", { action: "created", issue, comment });
  await github("issue_comment", { action: "created", issue, comment: { ...comment, id: 8, body: "a note to myself" } });
  await github("issue_comment", { action: "created", issue, comment: { ...comment, id: 9, author_association: "NONE" } });
  expect(await look()).toMatchObject([{ status: "Seen", replies: [{ id: "c7", text: "Fixed in the next beta.", mine: false }] }]);
  await github("issues", { action: "labeled", issue, label: { name: "planned" } });
  expect((await look())[0].status).toBe("Planned");
  await github("issues", { action: "closed", issue: { ...issue, state_reason: "completed" } });
  expect((await look())[0].status).toBe("Done");
});

test("more is added to the issue, and all of it goes when it is deleted", async () => {
  const { t, post, settle, look } = start();
  await post("/v1/send", message);
  await settle();
  const issue = number;
  const said = { id, key, reply: "d".repeat(32), text: "It happened again" };
  expect((await post("/v1/add", said)).status).toBe(200);
  expect((await post("/v1/add", said)).status).toBe(200);
  await settle();
  expect(asked[1]).toMatchObject({ method: "POST", path: `issues/${issue}/comments` });
  expect(asked).toHaveLength(2);
  const added = 1000 + number;
  expect((await post("/v1/delete", { id, key })).status).toBe(200);
  await settle();
  expect(asked.slice(2).map((a) => a.method + " " + a.path)).toEqual([`DELETE issues/comments/${added}`, `PATCH issues/${issue}`]);
  expect(await look()).toEqual([]);
  expect(await t.run((ctx) => ctx.db.query("replies").collect())).toEqual([]);
});

test("GitHub being down loses nothing", async () => {
  const { t, post, settle } = start();
  down = true;
  await post("/v1/send", message);
  vi.runOnlyPendingTimers();
  await t.finishInProgressScheduledFunctions();
  down = false;
  await settle();
  expect(asked).toHaveLength(1);
});

test("what isn't as the app sends it is refused", async () => {
  const { t, post } = start();
  const bad = [{ id: "short" }, { key: 1 }, { kind: "Spam" }, { text: "x".repeat(5001) }, { about: "x".repeat(81) }, { app: { a: 1 } }];
  for (const change of bad) expect((await post("/v1/send", { ...message, ...change })).status, JSON.stringify(change).slice(0, 40)).toBe(400);
  expect((await t.fetch("/v1/send", { method: "POST", body: "{" })).status).toBe(400);
  expect((await t.fetch("/v1/send", { method: "POST", body: "x".repeat(70_000) })).status).toBe(413);
  const png = await t.fetch("/v1/picture", { method: "POST", body: new Uint8Array([0x89, 0x50, 0x4e, 0x47]), headers: { "X-Sheaf-Thread": id, "X-Sheaf-Key": key } });
  expect(png.status).toBe(415);
});

test("a flood is turned away", async () => {
  const { post } = start();
  const codes = [];
  for (let i = 0; i < 125; i++) codes.push((await post("/v1/send", { ...message, id: i.toString(16).padStart(32, "0") })).status);
  expect(codes.filter((c) => c === 200)).toHaveLength(120);
  expect(codes.at(-1)).toBe(429);
});
