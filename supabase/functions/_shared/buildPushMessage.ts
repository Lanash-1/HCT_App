export const MAX_BODY_LENGTH = 140;
const DEFAULT_ACTOR_NAME = "Your challenger";

export type PushType = "day_complete" | "cheer" | "nudge" | "recap_ready";

/**
 * One channel per event type (docs/TECH_STACK.md §4) so the client can route each push to the
 * right in-app surface, and so a user can mute nudges without muting cheers.
 *
 * Kept in sync with PushChannels.kt on the client — the ids are the contract between them.
 */
export const PUSH_CHANNELS: Record<PushType, string> = {
  day_complete: "belay_day_complete",
  cheer: "belay_cheer",
  nudge: "belay_nudge",
  recap_ready: "belay_recap_ready",
};

const TITLES: Record<PushType, (actorName: string) => string> = {
  day_complete: (actorName) => `${actorName} finished the day`,
  cheer: (actorName) => `${actorName} cheered you on`,
  nudge: (actorName) => `${actorName} nudged you`,
  recap_ready: () => "Your weekly recap is ready",
};

const DEFAULT_BODIES: Partial<Record<PushType, string>> = {
  day_complete: "Every habit checked off.",
  recap_ready: "See how your week went.",
};

function truncate(text: string): string {
  return text.length <= MAX_BODY_LENGTH ? text : `${text.slice(0, MAX_BODY_LENGTH - 1)}…`;
}

/** The FCM HTTP v1 `message` object minus the per-device `token`, which the sender fills in. */
export interface PushMessage {
  notification: { title: string; body: string };
  data: { type: string; challenge_id: string };
  android: { notification: { channelId: string }; priority: "HIGH" | "NORMAL" };
}

/**
 * Builds the FCM payload for one event. Pure — the send itself lives in fcm.ts.
 *
 * The body of a cheer/nudge is the witness's own typed message (docs/TECH_STACK.md §12), never
 * canned tone copy, so it is passed through rather than generated here.
 *
 * `android.priority` is upper-case because that is what the FCM HTTP v1 API's AndroidConfig
 * enum accepts (the legacy Admin SDK lower-cased it).
 */
export function buildPushMessage(
  { type, actorName, challengeId, message }: { type: string; actorName?: string; challengeId: string; message?: string },
): PushMessage {
  const title = TITLES[type as PushType];
  if (!title) throw new Error(`Unknown push type: ${type}`);
  const pushType = type as PushType;

  const name = typeof actorName === "string" && actorName.trim().length > 0 ? actorName : DEFAULT_ACTOR_NAME;
  const body = typeof message === "string" && message.trim().length > 0 ? message : DEFAULT_BODIES[pushType] || "";

  return {
    notification: { title: title(name), body: truncate(body) },
    // The data block is what the client reads to deep-link into the right screen; a
    // notification-only push would land the user on whatever tab was last open.
    data: { type, challenge_id: challengeId },
    android: { notification: { channelId: PUSH_CHANNELS[pushType] }, priority: pushType === "nudge" ? "HIGH" : "NORMAL" },
  };
}
