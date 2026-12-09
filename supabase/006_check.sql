-- Self-check for 006 (leave_table, delete_table, delete_app). Throwaway users in a transaction, rolled back.
begin;

insert into auth.users (id, email) values
  ('00000000-0000-4000-8000-0000000000a1', 'host@check.local'),
  ('00000000-0000-4000-8000-0000000000b1', 'tester1@check.local'),
  ('00000000-0000-4000-8000-0000000000b2', 'tester2@check.local'),
  ('00000000-0000-4000-8000-0000000000b3', 'tester3@check.local');
insert into public.apps (id, owner_id, platform, package_name, name)
  values ('00000000-0000-4000-8000-0000000000c1', '00000000-0000-4000-8000-0000000000a1', 'android', 'check.local.app', 'Check');
-- Two tables of 5 seats: d1 has a verified, a mid-test and a joined tester; d2 is empty.
insert into public.tables (id, app_id, owner_id, seats, filled) values
  ('00000000-0000-4000-8000-0000000000d1', '00000000-0000-4000-8000-0000000000c1', '00000000-0000-4000-8000-0000000000a1', 5, 3),
  ('00000000-0000-4000-8000-0000000000d2', '00000000-0000-4000-8000-0000000000c1', '00000000-0000-4000-8000-0000000000a1', 5, 0);
insert into public.table_members (table_id, user_id, status) values
  ('00000000-0000-4000-8000-0000000000d1', '00000000-0000-4000-8000-0000000000b1', 'verified'),
  ('00000000-0000-4000-8000-0000000000d1', '00000000-0000-4000-8000-0000000000b2', 'installed'),
  ('00000000-0000-4000-8000-0000000000d1', '00000000-0000-4000-8000-0000000000b3', 'joined');

do $$
declare
  host uuid := '00000000-0000-4000-8000-0000000000a1';
  d1 uuid := '00000000-0000-4000-8000-0000000000d1';
  c0 int; n int;
begin
  c0 := (select credits from public.profiles where id = host);

  -- 1. A verified tester can't leave.
  perform set_config('request.jwt.claims', '{"sub":"00000000-0000-4000-8000-0000000000b1","role":"authenticated"}', true);
  begin perform public.leave_table(d1); assert false, 'verified tester should not leave';
  exception when raise_exception then null; end;

  -- 2. A joined tester leaves: row gone, seat freed.
  perform set_config('request.jwt.claims', '{"sub":"00000000-0000-4000-8000-0000000000b3","role":"authenticated"}', true);
  perform public.leave_table(d1);
  assert (select filled from public.tables where id = d1) = 2, 'leaving should free the seat';
  assert not exists (select 1 from public.table_members where table_id = d1 and user_id = '00000000-0000-4000-8000-0000000000b3'), 'member row should be gone';

  -- 3. Only the host deletes.
  begin perform public.delete_table(d1); assert false, 'non-host should not delete';
  exception when raise_exception then null; end;
  begin perform public.delete_app('00000000-0000-4000-8000-0000000000c1'); assert false, 'non-owner should not delete the app';
  exception when raise_exception then null; end;

  -- 4. Host deletes d1: 5 seats - 2 used (verified + mid-test) = 3 back.
  perform set_config('request.jwt.claims', '{"sub":"00000000-0000-4000-8000-0000000000a1","role":"authenticated"}', true);
  n := public.delete_table(d1);
  assert n = 3, format('delete_table should refund 3, got %s', n);
  assert (select credits from public.profiles where id = host) = c0 + 3, 'credits should go up by 3';
  assert not exists (select 1 from public.table_members where table_id = d1), 'members should cascade';

  -- 5. Removing the app deletes the empty d2 (5 back) and the app.
  n := public.delete_app('00000000-0000-4000-8000-0000000000c1');
  assert n = 5, format('delete_app should refund 5, got %s', n);
  assert not exists (select 1 from public.apps where id = '00000000-0000-4000-8000-0000000000c1'), 'app should be gone';
  assert (select credits from public.profiles where id = host) = c0 + 8, 'total refund should be 8';

  raise notice '006 check ok';
end $$;

rollback;
