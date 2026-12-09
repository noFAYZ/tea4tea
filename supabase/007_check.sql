-- Self-check for 007 (delete_account). Throwaway users in a transaction, rolled back.
begin;
insert into auth.users (id, email) values
  ('00000000-0000-4000-8000-0000000000a1', 'host@check.local'),
  ('00000000-0000-4000-8000-0000000000b1', 'leaver@check.local');
insert into public.apps (id, owner_id, platform, package_name, name) values
  ('00000000-0000-4000-8000-0000000000c1', '00000000-0000-4000-8000-0000000000a1', 'android', 'check.local.host', 'Host app'),
  ('00000000-0000-4000-8000-0000000000c2', '00000000-0000-4000-8000-0000000000b1', 'android', 'check.local.leaver', 'Leaver app');
insert into public.tables (id, app_id, owner_id, seats, filled) values
  ('00000000-0000-4000-8000-0000000000d1', '00000000-0000-4000-8000-0000000000c1', '00000000-0000-4000-8000-0000000000a1', 5, 1),
  ('00000000-0000-4000-8000-0000000000d2', '00000000-0000-4000-8000-0000000000c2', '00000000-0000-4000-8000-0000000000b1', 5, 0);
insert into public.table_members (table_id, user_id, status) values
  ('00000000-0000-4000-8000-0000000000d1', '00000000-0000-4000-8000-0000000000b1', 'installed');

do $$
begin
  perform public.delete_account('00000000-0000-4000-8000-0000000000b1');
  assert (select filled from public.tables where id = '00000000-0000-4000-8000-0000000000d1') = 0, 'seat at the host table should open up';
  assert not exists (select 1 from public.tables where owner_id = '00000000-0000-4000-8000-0000000000b1'), 'their tables should be gone';
  assert not exists (select 1 from public.apps where owner_id = '00000000-0000-4000-8000-0000000000b1'), 'their apps should be gone';
  delete from auth.users where id = '00000000-0000-4000-8000-0000000000b1'; -- what the admin API does next
  assert not exists (select 1 from public.profiles where id = '00000000-0000-4000-8000-0000000000b1'), 'profile should cascade';
  assert not exists (select 1 from public.table_members where user_id = '00000000-0000-4000-8000-0000000000b1'), 'memberships should cascade';
  raise notice '007 check ok';
end $$;
rollback;
