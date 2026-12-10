-- Self-check for 010 (rolls back). Run after 010_steps.sql.
begin;
do $$
declare host uuid := gen_random_uuid(); u uuid := gen_random_uuid(); app uuid; tab uuid; m record; c0 int; c1 int;
begin
  insert into auth.users (id, email) values (host, host || '@example.com'), (u, u || '@example.com');
  insert into public.apps (owner_id, package_name, name) values (host, 'com.example.stepcheck', 'S') returning id into app;
  insert into public.tables (app_id, owner_id, seats) values (app, host, 5) returning id into tab;
  insert into public.table_members (table_id, user_id) values (tab, u);
  perform set_config('request.jwt.claims', json_build_object('sub', u)::text, true);

  perform public.set_step(tab, 'group', true);
  perform public.set_step(tab, 'optin', true);
  perform public.set_step(tab, 'optin', false);
  select * into m from public.table_members where table_id = tab and user_id = u;
  assert m.group_at is not null and m.optin_at is null and m.status = 'joined', 'group/optin toggles';

  perform public.set_step(tab, 'install', true);
  select * into m from public.table_members where table_id = tab and user_id = u;
  assert m.status = 'installed' and m.streak_start is not null and m.optin_at is not null, 'install starts the 14 days';

  begin perform public.claim_credit(tab); assert false, 'claimed before 14 days';
  exception when raise_exception then null; end;

  -- Phone last saw it 3 days ago: the run is broken, no credit.
  update public.table_members set streak_start = now() - interval '15 days', last_seen = now() - interval '3 days' where table_id = tab and user_id = u;
  begin perform public.claim_credit(tab); assert false, 'claimed with a stale phone check';
  exception when raise_exception then null; end;

  update public.table_members set last_seen = null where table_id = tab and user_id = u;
  select credits into c0 from public.profiles where id = u;
  perform public.claim_credit(tab);
  select credits into c1 from public.profiles where id = u;
  assert c1 = c0 + 1, 'credit added';
  assert (select status from public.table_members where table_id = tab and user_id = u) = 'verified', 'verified';
  begin perform public.claim_credit(tab); assert false, 'claimed twice';
  exception when raise_exception then null; end;
  begin perform public.set_step(tab, 'install', false); assert false, 'verified test undone';
  exception when raise_exception then null; end;
  raise notice '010 check passed';
end $$;
rollback;
