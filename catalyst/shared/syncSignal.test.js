const { test } = require("node:test");
const assert = require("node:assert/strict");
const { syncRecipients, buildSyncMessage } = require("./syncSignal.js");

const challenge = { challenge_id: "c1", challenger_user_id: "u1", witness_user_id: "u2" };

test("a write by one member signals only the other member", () => {
  assert.deepEqual(syncRecipients(challenge, "u1"), ["u2"]);
  assert.deepEqual(syncRecipients(challenge, "u2"), ["u1"]);
});

test("a server-side write (no actor) signals both members", () => {
  assert.deepEqual(syncRecipients(challenge, null), ["u1", "u2"]);
});

test("a challenge without a witness signals nobody but the challenger, and never a stranger", () => {
  assert.deepEqual(syncRecipients({ ...challenge, witness_user_id: null }, "u1"), []);
  assert.deepEqual(syncRecipients({ ...challenge, witness_user_id: null }, null), ["u1"]);
});

test("someone witnessing their own challenge gets one signal, not two", () => {
  assert.deepEqual(syncRecipients({ ...challenge, witness_user_id: "u1" }, null), ["u1"]);
});

test("the sync message is data-only, so it never shows in the tray", () => {
  const message = buildSyncMessage("c1");
  assert.deepEqual(message.data, { type: "sync", challenge_id: "c1" });
  assert.equal("notification" in message, false);
  assert.equal(message.android.priority, "HIGH");
});
