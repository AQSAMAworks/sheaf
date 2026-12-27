// SPDX-License-Identifier: GPL-3.0-or-later
// Reads the token GitHub signs for a workflow run.
const ISSUER = "https://token.actions.githubusercontent.com";

let keys = { found: [], at: 0 };

async function signingKey(id) {
  const old = Date.now() - keys.at;
  if (old > 3_600_000 || (old > 10_000 && !keys.found.some((key) => key.kid === id))) {
    const answer = await fetch(`${ISSUER}/.well-known/jwks`);
    if (!answer.ok) throw new Error("GitHub's keys are out of reach");
    keys = { found: (await answer.json()).keys, at: Date.now() };
  }
  return keys.found.find((key) => key.kid === id);
}

const bytes = (text) => Uint8Array.from(atob(text.replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0));
const json = (text) => JSON.parse(new TextDecoder().decode(bytes(text)));

/** What GitHub says about the run that asks, or null. */
export async function claimsOf(request, env, findKey = signingKey) {
  const parts = (request.headers.get("authorization") ?? "").replace(/^Bearer /, "").split(".");
  if (parts.length !== 3) return null;
  let head, claims, signature;
  try {
    [head, claims, signature] = [json(parts[0]), json(parts[1]), bytes(parts[2])];
  } catch {
    return null;
  }
  const now = Date.now() / 1000;
  if (head.alg !== "RS256" || claims.iss !== ISSUER || claims.aud !== env.AUDIENCE) return null;
  if (!(claims.exp > now) || claims.nbf > now + 60 || claims.repository_owner_id !== env.OWNER_ID) return null;
  const jwk = await findKey(head.kid);
  if (!jwk) return null;
  const rsa = { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" };
  const key = await crypto.subtle.importKey("jwk", { kty: jwk.kty, n: jwk.n, e: jwk.e }, rsa, false, ["verify"]);
  const signed = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  return (await crypto.subtle.verify(rsa, key, signature, signed)) ? claims : null;
}
