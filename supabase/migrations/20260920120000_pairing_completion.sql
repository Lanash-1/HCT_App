-- Completing a pairing is the one write in Belay made by someone other than the row's creator.
-- The client used to do it with an upsert, but Postgres evaluates the INSERT policy's WITH CHECK
-- (`from_user_id = auth.uid()`) on an INSERT … ON CONFLICT DO UPDATE even when the row already
-- exists — so the witness's write was rejected with 42501 and the pairing stayed pending on the
-- server. The client now completes a pairing with a plain UPDATE, which lets the update policy
-- say exactly what that update may be: a pending row, becoming paired, with the caller as to_user_id.

drop policy pairings_update on public.pairings;

create policy pairings_update on public.pairings for update to authenticated
  using (status = 'pending')
  with check (status = 'paired' and to_user_id = auth.uid());

-- Only the two columns a completion touches. (pairing_id/from_user_id/created_at were never
-- meant to change after creation; pair_code neither.)
revoke update on public.pairings from authenticated;
grant update (to_user_id, status) on public.pairings to authenticated;
