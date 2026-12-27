// SPDX-License-Identifier: GPL-3.0-or-later
import assert from "node:assert/strict";
import test from "node:test";
import { claimsOf } from "../src/auth.js";

const env = { AUDIENCE: "store", OWNER_ID: "7" };
const rsa = { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]) };
const [github, stranger] = await Promise.all([1, 2].map(() => crypto.subtle.generateKey(rsa, true, ["sign", "verify"])));
const jwk = await crypto.subtle.exportKey("jwk", github.publicKey);
const findKey = async (id) => (id === "a" ? jwk : undefined);

async function ask({ claims = {}, head = {}, by = github, spoil = (token) => token } = {}) {
  const now = Math.floor(Date.now() / 1000);
  const text = (value) => Buffer.from(JSON.stringify(value)).toString("base64url");
  const signed = `${text({ alg: "RS256", kid: "a", ...head })}.${text({
    iss: "https://token.actions.githubusercontent.com", aud: "store", exp: now + 300, nbf: now - 10,
    repository_owner_id: "7", repository: "me/app", run_id: "1", ...claims,
  })}`;
  const signature = Buffer.from(await crypto.subtle.sign(rsa, by.privateKey, Buffer.from(signed))).toString("base64url");
  const headers = { authorization: `Bearer ${spoil(`${signed}.${signature}`)}` };
  return claimsOf(new Request("https://store/", { headers }), env, findKey);
}

test("takes what GitHub signed for a run of the organization", async () => {
  assert.equal((await ask()).run_id, "1");
});

test("refuses everything else", async () => {
  const past = Math.floor(Date.now() / 1000) - 10;
  for (const wrong of [
    { claims: { repository_owner_id: "8" } }, { claims: { aud: "another" } }, { claims: { iss: "https://example.com" } },
    { claims: { exp: past } }, { claims: { exp: undefined } }, { claims: { nbf: past + 600 } },
    { head: { alg: "none" } }, { head: { kid: "b" } }, { by: stranger },
    { spoil: () => "" }, { spoil: () => "a.b.c" }, { spoil: (token) => token.replace(/\.[^.]*$/, ".") },
  ]) assert.equal(await ask(wrong), null, JSON.stringify(wrong));
});
