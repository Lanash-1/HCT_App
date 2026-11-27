const { test } = require("node:test");
const assert = require("node:assert/strict");
const { isPushAllowed, resolvePushRecipientId, selectSendableTokens } = require("./pushRouting.js");

const challenge = { challenger_user_id: "challenger-1", witness_user_id: "witness-1" };

test("a completed day goes to the witness — the one person allowed to see it", () => {
  assert.deepStrictEqual(resolvePushRecipientId({ type: "day_complete", challenge }), "witness-1");
});

test("cheers and nudges go back to the challenger", () => {
  assert.deepStrictEqual(resolvePushRecipientId({ type: "cheer", challenge }), "challenger-1");
  assert.deepStrictEqual(resolvePushRecipientId({ type: "nudge", challenge }), "challenger-1");
});

test("a recap goes to the challenger it is about", () => {
  assert.deepStrictEqual(resolvePushRecipientId({ type: "recap_ready", challenge }), "challenger-1");
});

test("returns null when the challenge has no witness yet, rather than an undefined recipient", () => {
  assert.deepStrictEqual(resolvePushRecipientId({ type: "day_complete", challenge: { challenger_user_id: "c", witness_user_id: null } }), null);
});

test('a nudge is suppressed when the challenger turned "let X nudge me" off', () => {
  assert.deepStrictEqual(isPushAllowed({ type: "nudge", recipientProfile: { notif_allow_nudge: false } }), false);
});

test("a nudge is allowed when the toggle is on", () => {
  assert.deepStrictEqual(isPushAllowed({ type: "nudge", recipientProfile: { notif_allow_nudge: true } }), true);
});

test("the nudge toggle does not silence cheers — it is scoped to nudges only", () => {
  assert.deepStrictEqual(isPushAllowed({ type: "cheer", recipientProfile: { notif_allow_nudge: false } }), true);
});

test("a missing profile blocks the send rather than guessing a preference", () => {
  assert.deepStrictEqual(isPushAllowed({ type: "nudge", recipientProfile: null }), false);
});

test("a profile with no stored preference defaults to allowing nudges, matching profile creation", () => {
  assert.deepStrictEqual(isPushAllowed({ type: "nudge", recipientProfile: {} }), true);
});

test("de-duplicates tokens so a device registered twice is not notified twice", () => {
  assert.deepStrictEqual(selectSendableTokens([{ token: "a" }, { token: "b" }, { token: "a" }]), ["a", "b"]);
});

test("drops blank and non-string entries left by a partial write", () => {
  assert.deepStrictEqual(selectSendableTokens([{ token: "a" }, { token: "" }, { token: null }, { token: 42 }]), ["a"]);
});

test("returns nothing for a user that never registered a device", () => {
  assert.deepStrictEqual(selectSendableTokens([]), []);
  assert.deepStrictEqual(selectSendableTokens(null), []);
});
