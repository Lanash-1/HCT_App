/**
 * Who a given push goes to, and whether it may be sent at all.
 *
 * Kept pure and separate from buildPushMessage so the "a miss is visible to exactly one person"
 * rule (PRD §7) is expressed in one testable place: a challenger's day state only ever addresses
 * that challenge's single witness, and never anyone else.
 */

export interface ChallengeParties {
  challenger_user_id: string;
  witness_user_id: string | null;
}

/** The recipient's user id, or null when there is nobody to send to. */
export function resolvePushRecipientId({ type, challenge }: { type: string; challenge: ChallengeParties | null | undefined }): string | null {
  if (!challenge) return null;
  const recipient = type === "day_complete" ? challenge.witness_user_id : challenge.challenger_user_id;
  return recipient || null;
}

/**
 * The Profile "let X nudge me" toggle (PRD §5.5) is enforced here, server-side — a witness's
 * client can't be trusted to respect a preference stored on someone else's profile.
 */
export function isPushAllowed(
  { type, recipientProfile }: { type: string; recipientProfile: { notif_allow_nudge?: boolean | null } | null | undefined },
): boolean {
  if (!recipientProfile) return false;
  if (type !== "nudge") return true;
  return recipientProfile.notif_allow_nudge !== false;
}

/**
 * Device tokens worth attempting, from the recipient's `push_tokens` rows, de-duplicated and
 * cleaned of anything that isn't a usable token.
 */
export function selectSendableTokens(rows: Array<{ token: unknown }> | null | undefined): string[] {
  if (!Array.isArray(rows)) return [];
  const tokens = rows.map((row) => row?.token).filter((token): token is string => typeof token === "string" && token.trim().length > 0);
  return [...new Set(tokens)];
}
