-- Self-check for 005 (check_in + reject_member). Runs on throwaway users inside a transaction, then rolls back.
-- Run like a migration; an `assert` failure aborts with the message. Leaves no data behind.
begin;

insert into auth.users (id, email) values
  ('00000000-0000-4000-8000-0000000000a1', 'host@check.local'),
  ('00000000-0000-4000-8000-0000000000b1', 'tester1@check.local'),
  ('00000000-0000-4000-8000-0000000000b2', 'tester2@check.local');
insert into public.apps (id, owner_id, platform, package_name, name)
  values ('00000000-0000-4000-8000-0000000000c1', '00000000-0000-4000-8000-0000000000a1', 'android', 'check.local.app', 'Check');
insert into public.tables (id, app_id, owner_id, seats, filled)
  values ('00000000-0000-4000-8000-0000000000d1', '00000000-0000-4000-8000-0000000000c1', '00000000-0000-4000-8000-0000000000a1', 5, 2);
insert into public.table_members (table_id, user_id) values
  ('00000000-0000-4000-8000-0000000000d1', '00000000-0000-4000-8000-0000000000b1'),
  ('00000000-0000-4000-8000-0000000000d1', '00000000-0000-4000-8000-0000000000b2');

do $$
declare
  t uuid := '00000000-0000-4000-8000-0000000000d1';
  u1 uuid := '00000000-0000-4000-8000-0000000000b1';
  u2 uuid := '00000000-0000-4000-8000-0000000000b2';
  r record; c0 int; c1 int;
begin
  -- 1. App missing: stays joined.
  perform public.check_in(u1, array['other.app']);
  select * into r from public.table_members where table_id = t and user_id = u1;
  assert r.status = 'joined' and r.streak_start is null, 'missing app should stay joined';

  -- 2. First sighting starts the run.
  select * into r from public.check_in(u1, array['check.local.app']);
  assert r.status = 'installed' and r.days = 0, 'first sighting should start day 0';

  -- 3. 13 days in, checked yesterday: still running, day 13.
  update public.table_members set streak_start = now() - interval '13 days 1 hour', last_seen = now() - interval '1 day' where table_id = t and user_id = u1;
  select * into r from public.check_in(u1, array['check.local.app']);
  assert r.status = 'installed' and r.days = 13, 'day 13 should still be installed';

  -- 4. 14 days: verified, +1 credit and a ledger row, exactly once.
  select credits into c0 from public.profiles where id = u1;
  update public.table_members set streak_start = now() - interval '14 days 1 hour' where table_id = t and user_id = u1;
  perform public.check_in(u1, array['check.local.app']);
  perform public.check_in(u1, array['check.local.app']);
  select credits into c1 from public.profiles where id = u1;
  assert (select status from public.table_members where table_id = t and user_id = u1) = 'verified', 'should verify at 14 days';
  assert c1 = c0 + 1, 'credit should be added exactly once';
  assert (select count(*) from public.credit_ledger where user_id = u1 and reason = 'verified test') = 1, 'one ledger row';

  -- 5. Gap over 48h restarts the run.
  update public.table_members set status = 'installed', streak_start = now() - interval '10 days', last_seen = now() - interval '3 days' where table_id = t and user_id = u2;
  select * into r from public.check_in(u2, array['check.local.app']);
  assert r.days = 0, 'a 3-day gap should restart at day 0';

  -- 6. Uninstalled: back to joined, run cleared.
  perform public.check_in(u2, array[]::text[]);
  assert (select streak_start from public.table_members where table_id = t and user_id = u2) is null, 'uninstall should clear the run';

  -- 7. Host rejects tester 2: seat freed. Non-hosts and verified testers can't be rejected.
  perform set_config('request.jwt.claims', '{"sub":"00000000-0000-4000-8000-0000000000a1","role":"authenticated"}', true);
  perform public.reject_member(t, u2);
  assert (select filled from public.tables where id = t) = 1, 'reject should free the seat';
  begin
    perform public.reject_member(t, u1);
    assert false, 'verified tester should not be rejectable';
  exception when raise_exception then null;
  end;
  perform set_config('request.jwt.claims', '{"sub":"00000000-0000-4000-8000-0000000000b1","role":"authenticated"}', true);
  begin
    perform public.reject_member(t, u2);
    assert false, 'non-host should not reject';
  exception when raise_exception then null;
  end;

  raise notice '005 check ok';
end $$;

rollback;
