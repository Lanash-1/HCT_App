const { test } = require("node:test");
const assert = require("node:assert/strict");
const { buildPushMessage, PUSH_CHANNELS } = require("./buildPushMessage.js");

test("a completed day tells the witness who finished", () => {
  const message = buildPushMessage({ type: "day_complete", actorName: "Arun", challengeId: "c1" });

  assert.deepStrictEqual(message.notification.title, "Arun finished the day");
  assert.deepStrictEqual(message.data.type, "day_complete");
  assert.deepStrictEqual(message.data.challenge_id, "c1");
  assert.deepStrictEqual(message.android.notification.channelId, PUSH_CHANNELS.day_complete);
});

test("a cheer carries the witness-typed message as the body, not canned copy", () => {
  const message = buildPushMessage({ type: "cheer", actorName: "Meera", challengeId: "c1", message: "Ten days!" });

  assert.deepStrictEqual(message.notification.title, "Meera cheered you on");
  assert.deepStrictEqual(message.notification.body, "Ten days!");
  assert.deepStrictEqual(message.android.notification.channelId, PUSH_CHANNELS.cheer);
});

test("a nudge is titled as a nudge and routed to its own channel", () => {
  const message = buildPushMessage({ type: "nudge", actorName: "Meera", challengeId: "c1", message: "Don't forget!" });

  assert.deepStrictEqual(message.notification.title, "Meera nudged you");
  assert.deepStrictEqual(message.notification.body, "Don't forget!");
  assert.deepStrictEqual(message.android.notification.channelId, PUSH_CHANNELS.nudge);
});

test("a nudge is high priority, everything else normal — in FCM v1's upper-case enum", () => {
  assert.deepStrictEqual(buildPushMessage({ type: "nudge", challengeId: "c1", message: "x" }).android.priority, "HIGH");
  assert.deepStrictEqual(buildPushMessage({ type: "cheer", challengeId: "c1", message: "x" }).android.priority, "NORMAL");
});

test("a ready recap points at the recap screen", () => {
  const message = buildPushMessage({ type: "recap_ready", challengeId: "c1" });

  assert.deepStrictEqual(message.notification.title, "Your weekly recap is ready");
  assert.deepStrictEqual(message.android.notification.channelId, PUSH_CHANNELS.recap_ready);
});

test('falls back to a neutral actor name rather than rendering "undefined finished the day"', () => {
  const message = buildPushMessage({ type: "day_complete", actorName: undefined, challengeId: "c1" });

  assert.deepStrictEqual(message.notification.title, "Your challenger finished the day");
});

test("rejects an unknown event type instead of sending an empty notification", () => {
  assert.throws(() => buildPushMessage({ type: "not_a_real_event", challengeId: "c1" }), Error, "Unknown push type");
});

test("truncates an over-long body so the tray notification stays readable", () => {
  const message = buildPushMessage({ type: "cheer", actorName: "Meera", challengeId: "c1", message: "x".repeat(200) });

  assert.ok(message.notification.body.length <= 140);
});
