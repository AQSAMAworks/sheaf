// SPDX-License-Identifier: GPL-3.0-or-later
// Where the workflows of AQSAMAworks keep what they build. docs/artifacts.md explains.
//
// A workflow run proves who it is with the token GitHub signs for it (OIDC), so no repository holds a secret for this.
// A run writes only under its own number; it reads what its own repository wrote. People download with the link a run
// prints, which carries a random key. Each artifact is one Durable Object that erases itself when its time is up.
import { DurableObject } from "cloudflare:workers";
import { claimsOf } from "./auth.js";

const NAME = /^(?!\.)[A-Za-z0-9._+-]{1,200}$/;
const PASSED = "passed"; // Instead of a run number: notes that some files passed, which later runs ask for.
const CHUNK = 1024 * 1024;
const LONGEST_HOURS = 90 * 24;

const reply = (status, value) => Response.json(value, { status, headers: { "cache-control": "no-store" } });
const refuse = (status, error) => reply(status, { error });

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const [version, owner, repo, run, name, file, ...more] = url.pathname.slice(1).split("/");
    if (version !== "v1" || more.length || ![owner, repo, run, name].every((part) => NAME.test(part ?? ""))) {
      return refuse(404, "There is nothing here");
    }
    if (file !== undefined && !NAME.test(file)) return refuse(400, "That is no file name");
    const reading = request.method === "GET" || request.method === "HEAD";
    if (!reading && request.method !== "PUT" && request.method !== "DELETE") return refuse(405, "GET, PUT or DELETE");

    const linked = reading && file && url.searchParams.has("key");
    if (!linked) {
      const claims = await claimsOf(request, env);
      if (!claims) return refuse(401, "Only a workflow run of the organization may do this");
      if (claims.repository.toLowerCase() !== `${owner}/${repo}`.toLowerCase()) return refuse(403, "Another repository's");
      if (!reading && run !== PASSED && run !== claims.run_id) return refuse(403, "Another run's");
    }
    return ctx.exports.Artifact.getByName(`${owner}/${repo}/${run}/${name}`.toLowerCase()).fetch(request);
  },
};

export class Artifact extends DurableObject {
  async fetch(request) {
    const url = new URL(request.url);
    const file = url.pathname.split("/")[6];
    if (request.method === "DELETE") {
      await this.erase();
      return reply(200, {});
    }
    if (request.method === "PUT") return file ? this.write(file, url, request) : refuse(400, "Name the file");

    // The alarm is the one sign that something is kept here; asking for tables would create them.
    const until = await this.ctx.storage.getAlarm();
    if (until === null || until <= Date.now()) return refuse(404, "Not here, or its time is up");
    const files = this.sql("SELECT name, size, sha256, key, type, upload FROM files ORDER BY name");
    if (!file) return reply(200, { until, files: files.map(({ name, size, sha256 }) => ({ name, size, sha256 })) });
    const found = files.find((one) => one.name === file);
    if (!found || (url.searchParams.has("key") && !same(url.searchParams.get("key"), found.key))) {
      return refuse(404, "Not here, or its time is up");
    }
    return this.read(found, request.method === "HEAD");
  }

  sql(query, ...values) {
    return this.ctx.storage.sql.exec(query, ...values).toArray();
  }

  async write(file, url, request) {
    const asked = (name, fallback) => Number(url.searchParams.get(name) ?? fallback);
    const [part, parts, hours] = [asked("part", 0), asked("parts", 1), asked("hours", 24)];
    const upload = url.searchParams.get("upload") ?? "";
    const sha256 = url.searchParams.get("sha256") ?? "";
    if (![part, parts].every(Number.isInteger) || part < 0 || part >= parts || parts > 64) return refuse(400, "Which part?");
    if (!(hours > 0 && hours <= LONGEST_HOURS)) return refuse(400, `hours goes up to ${LONGEST_HOURS}`);
    if (!/^[0-9a-f]{32}$/.test(upload) || !/^[0-9a-f]{64}$/.test(sha256)) return refuse(400, "upload or sha256 is missing");

    // Before the first byte, so that an upload that breaks off is erased as well.
    const until = Date.now() + hours * 3_600_000;
    if (((await this.ctx.storage.getAlarm()) ?? 0) < until) await this.ctx.storage.setAlarm(until);
    this.sql(`CREATE TABLE IF NOT EXISTS files (name TEXT PRIMARY KEY, size INTEGER, sha256 TEXT, key TEXT, type TEXT,
      upload TEXT)`);
    this.sql("CREATE TABLE IF NOT EXISTS parts (name TEXT, upload TEXT, part INTEGER, size INTEGER, PRIMARY KEY (name, upload, part))");
    this.sql(`CREATE TABLE IF NOT EXISTS chunks (name TEXT, upload TEXT, part INTEGER, place INTEGER, data BLOB,
      PRIMARY KEY (name, upload, part, place)) WITHOUT ROWID`);
    this.sql("DELETE FROM chunks WHERE name = ? AND upload = ? AND part = ?", file, upload, part); // A second try.

    let [size, place, filled] = [0, 0, 0];
    let chunk = new Uint8Array(CHUNK);
    const keep = () => {
      this.sql("INSERT INTO chunks VALUES (?, ?, ?, ?, ?)", file, upload, part, place++, chunk.slice(0, filled).buffer);
      filled = 0;
    };
    for await (let piece of request.body ?? []) {
      size += piece.length;
      while (piece.length) {
        const taken = Math.min(piece.length, CHUNK - filled);
        chunk.set(piece.subarray(0, taken), filled);
        filled += taken;
        piece = piece.subarray(taken);
        if (filled === CHUNK) keep();
      }
    }
    if (filled) keep();
    if (size !== asked("size", -1)) return refuse(400, "The upload broke off");
    this.sql("INSERT OR REPLACE INTO parts VALUES (?, ?, ?, ?)", file, upload, part, size);

    const [{ count, total }] = this.sql(
      "SELECT count(*) AS count, sum(size) AS total FROM parts WHERE name = ? AND upload = ?", file, upload);
    if (count < parts) return reply(202, { count, parts });
    const before = this.sql("SELECT key, upload FROM files WHERE name = ?", file)[0];
    const key = before?.upload === upload ? before.key : crypto.randomUUID().replaceAll("-", "");
    const type = file.endsWith(".apk") ? "application/vnd.android.package-archive"
      : file.endsWith(".zip") ? "application/zip" : "application/octet-stream";
    this.sql("INSERT OR REPLACE INTO files VALUES (?, ?, ?, ?, ?, ?)", file, total, sha256, key, type, upload);
    this.sql("DELETE FROM chunks WHERE name = ? AND upload <> ?", file, upload);
    this.sql("DELETE FROM parts WHERE name = ? AND upload <> ?", file, upload);
    return reply(201, { url: `${url.origin}${url.pathname}?key=${key}`, until: await this.ctx.storage.getAlarm() });
  }

  read({ name, size, sha256, type, upload }, headOnly) {
    const places = headOnly ? [] : this.sql(
      "SELECT part, place FROM chunks WHERE name = ? AND upload = ? ORDER BY part, place", name, upload);
    const body = new ReadableStream({
      pull: (stream) => {
        const next = places.shift();
        if (!next) return stream.close();
        const row = this.sql("SELECT data FROM chunks WHERE name = ? AND upload = ? AND part = ? AND place = ?",
          name, upload, next.part, next.place)[0];
        if (!row) return stream.error(new Error("Erased while it was read"));
        stream.enqueue(new Uint8Array(row.data));
      },
    }, { highWaterMark: 1 });
    const headers = {
      "content-type": type, "content-length": String(size), "x-sha256": sha256, "cache-control": "no-store",
      "content-disposition": `attachment; filename="${name}"`, "x-content-type-options": "nosniff",
    };
    return new Response(headOnly ? null : body.pipeThrough(new FixedLengthStream(size)), { headers });
  }

  async erase() {
    await this.ctx.storage.deleteAlarm();
    await this.ctx.storage.deleteAll();
  }

  async alarm() {
    await this.erase();
  }
}

function same(one, other) {
  const [a, b] = [one, other].map((text) => new TextEncoder().encode(text));
  return a.length === b.length && crypto.subtle.timingSafeEqual(a, b);
}
