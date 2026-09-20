/**
 * Invoked by the Android client (AuthRepository.deleteAccount) to delete the signed-in account and
 * its data (PRD §6.3, docs/PRIVACY_POLICY.md "Data retention & deletion") — non-negotiable for
 * Play Store release. Identity comes from the verified JWT, never from a client-supplied field.
 *
 * There is deliberately no per-table cleanup here (the Cloud Functions version had a
 * `classifyChallengeForDeletion` step). The foreign keys in supabase/migrations encode the same
 * rules: `on delete cascade` from auth.users removes the profile, push tokens, the user's own
 * challenges (and, through them, habits, check-ins, interactions and recaps) and their pairings,
 * while `challenges.witness_user_id … on delete set null` leaves a challenge they merely witnessed
 * running with its witness cleared (PRD §6.7).
 */
import { json, requireUser, serviceClient } from "../_shared/supabase.ts";

Deno.serve(async (req) => {
  const user = await requireUser(req);
  if (user instanceof Response) return user;

  const { error } = await serviceClient().auth.admin.deleteUser(user.id);
  if (error) {
    console.error(`deleteUser(${user.id}) failed`, error);
    return json({ error: "Couldn't delete account" }, 500);
  }
  return json({ status: "success" });
});
