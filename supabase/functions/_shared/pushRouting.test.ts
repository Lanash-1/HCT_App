import { assertEquals } from "jsr:@std/assert@1";
import { isPushAllowed, resolvePushRecipientId, selectSendableTokens } from "./pushRouting.ts";

const challenge = { challenger_user_id: "challenger-1", witness_user_id: "witness-1" };

Deno.test("a completed day goes to the witness — the one person allowed to see it", () => {
  assertEquals(resolvePushRecipientId({ type: "day_complete", challenge }), "witness-1");
});

Deno.test("cheers and nudges go back to the challenger", () => {
  assertEquals(resolvePushRecipientId({ type: "cheer", challenge }), "challenger-1");
  assertEquals(resolvePushRecipientId({ type: "nudge", challenge }), "challenger-1");
});

Deno.test("a recap goes to the challenger it is about", () => {
  assertEquals(resolvePushRecipientId({ type: "recap_ready", challenge }), "challenger-1");
});

Deno.test("returns null when the challenge has no witness yet, rather than an undefined recipient", () => {
  assertEquals(resolvePushRecipientId({ type: "day_complete", challenge: { challenger_user_id: "c", witness_user_id: null } }), null);
});

Deno.test('a nudge is suppressed when the challenger turned "let X nudge me" off', () => {
  assertEquals(isPushAllowed({ type: "nudge", recipientProfile: { notif_allow_nudge: false } }), false);
});

Deno.test("a nudge is allowed when the toggle is on", () => {
  assertEquals(isPushAllowed({ type: "nudge", recipientProfile: { notif_allow_nudge: true } }), true);
});

Deno.test("the nudge toggle does not silence cheers — it is scoped to nudges only", () => {
  assertEquals(isPushAllowed({ type: "cheer", recipientProfile: { notif_allow_nudge: false } }), true);
});

Deno.test("a missing profile blocks the send rather than guessing a preference", () => {
  assertEquals(isPushAllowed({ type: "nudge", recipientProfile: null }), false);
});

Deno.test("a profile with no stored preference defaults to allowing nudges, matching profile creation", () => {
  assertEquals(isPushAllowed({ type: "nudge", recipientProfile: {} }), true);
});

Deno.test("de-duplicates tokens so a device registered twice is not notified twice", () => {
  assertEquals(selectSendableTokens([{ token: "a" }, { token: "b" }, { token: "a" }]), ["a", "b"]);
});

Deno.test("drops blank and non-string entries left by a partial write", () => {
  assertEquals(selectSendableTokens([{ token: "a" }, { token: "" }, { token: null }, { token: 42 }]), ["a"]);
});

Deno.test("returns nothing for a user that never registered a device", () => {
  assertEquals(selectSendableTokens([]), []);
  assertEquals(selectSendableTokens(null), []);
});
