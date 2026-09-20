import { assert, assertEquals, assertThrows } from "jsr:@std/assert@1";
import { buildPushMessage, PUSH_CHANNELS } from "./buildPushMessage.ts";

Deno.test("a completed day tells the witness who finished", () => {
  const message = buildPushMessage({ type: "day_complete", actorName: "Arun", challengeId: "c1" });

  assertEquals(message.notification.title, "Arun finished the day");
  assertEquals(message.data.type, "day_complete");
  assertEquals(message.data.challenge_id, "c1");
  assertEquals(message.android.notification.channelId, PUSH_CHANNELS.day_complete);
});

Deno.test("a cheer carries the witness-typed message as the body, not canned copy", () => {
  const message = buildPushMessage({ type: "cheer", actorName: "Meera", challengeId: "c1", message: "Ten days!" });

  assertEquals(message.notification.title, "Meera cheered you on");
  assertEquals(message.notification.body, "Ten days!");
  assertEquals(message.android.notification.channelId, PUSH_CHANNELS.cheer);
});

Deno.test("a nudge is titled as a nudge and routed to its own channel", () => {
  const message = buildPushMessage({ type: "nudge", actorName: "Meera", challengeId: "c1", message: "Don't forget!" });

  assertEquals(message.notification.title, "Meera nudged you");
  assertEquals(message.notification.body, "Don't forget!");
  assertEquals(message.android.notification.channelId, PUSH_CHANNELS.nudge);
});

Deno.test("a nudge is high priority, everything else normal — in FCM v1's upper-case enum", () => {
  assertEquals(buildPushMessage({ type: "nudge", challengeId: "c1", message: "x" }).android.priority, "HIGH");
  assertEquals(buildPushMessage({ type: "cheer", challengeId: "c1", message: "x" }).android.priority, "NORMAL");
});

Deno.test("a ready recap points at the recap screen", () => {
  const message = buildPushMessage({ type: "recap_ready", challengeId: "c1" });

  assertEquals(message.notification.title, "Your weekly recap is ready");
  assertEquals(message.android.notification.channelId, PUSH_CHANNELS.recap_ready);
});

Deno.test('falls back to a neutral actor name rather than rendering "undefined finished the day"', () => {
  const message = buildPushMessage({ type: "day_complete", actorName: undefined, challengeId: "c1" });

  assertEquals(message.notification.title, "Your challenger finished the day");
});

Deno.test("rejects an unknown event type instead of sending an empty notification", () => {
  assertThrows(() => buildPushMessage({ type: "not_a_real_event", challengeId: "c1" }), Error, "Unknown push type");
});

Deno.test("truncates an over-long body so the tray notification stays readable", () => {
  const message = buildPushMessage({ type: "cheer", actorName: "Meera", challengeId: "c1", message: "x".repeat(200) });

  assert(message.notification.body.length <= 140);
});
