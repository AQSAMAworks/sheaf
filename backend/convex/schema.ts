// SPDX-License-Identifier: GPL-3.0-or-later
import { defineSchema, defineTable } from "convex/server";
import { v } from "convex/values";

export const kind = v.union(v.literal("Problem"), v.literal("Request"), v.literal("Opinion"), v.literal("Thanks"));
export const status = v.union(v.literal("Sent"), v.literal("Seen"), v.literal("Planned"), v.literal("Done"), v.literal("Declined"));

// Nobody has an account. The app makes up an id and a key for each thread; whoever has the key may read it, add to it and
// delete it, and only the key's hash is kept here.
export default defineSchema({
  threads: defineTable({
    thread: v.string(),
    keyHash: v.string(),
    kind,
    status,
    text: v.string(),
    about: v.optional(v.string()),
    picture: v.optional(v.id("_storage")),
    // What the app said of itself and the phone, as the person could read before sending.
    app: v.record(v.string(), v.string()),
    // The issue it became in the private repository, once it has.
    issue: v.optional(v.number()),
  })
    .index("by_thread", ["thread"])
    .index("by_issue", ["issue"]),
  replies: defineTable({
    of: v.id("threads"),
    reply: v.string(),
    text: v.string(),
    mine: v.boolean(),
    // The comment on the issue: the one it was copied to, or came from.
    comment: v.optional(v.number()),
  })
    .index("by_thread", ["of"])
    .index("by_comment", ["comment"]),
  // Pictures come before the message they belong to. One whose message never came is deleted.
  pictures: defineTable({ thread: v.string(), keyHash: v.string(), file: v.id("_storage") }).index("by_thread", ["thread"]),
  // How often something happened in the hour that is on.
  counts: defineTable({ what: v.string(), hour: v.number(), times: v.number() }).index("by_what", ["what", "hour"]),
});
