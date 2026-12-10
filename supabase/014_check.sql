-- Self-check for 014, rolled back. Run after 014_credits.sql.
begin;
do $$
declare spots int; h uuid := gen_random_uuid(); t uuid := gen_random_uuid(); a uuid; tb uuid; got int;
begin
  spots := public.welcome_spots_left();
  assert spots between 0 and 15, 'spots out of range';
  -- a real signup takes a spot (if any), a test account never does
  insert into auth.users (id, email, raw_user_meta_data) values (h, 'check-host@example.com', '{}');
  select credits into got from public.profiles where id = h;
  assert got = case when spots > 0 then 12 else 0 end, 'welcome bonus wrong: ' || got;
  assert public.welcome_spots_left() = greatest(0, spots - 1), 'spot not taken';
  insert into auth.users (id, email, raw_user_meta_data) values (t, 'check-tester@x.tea4tea.test', '{}');
  select credits into got from public.profiles where id = t;
  assert got = 0, 'test account got a bonus';
  assert public.welcome_spots_left() = greatest(0, spots - 1), 'test account took a spot';
  -- giving: the tester hosts too, and tests the host's table
  update public.profiles set credits = 12 where id in (h, t);
  insert into public.apps (id, owner_id, name, package_name) values (gen_random_uuid(), h, 'Check', 'check.app') returning id into a;
  insert into public.tables (app_id, owner_id, seats, filled) values (a, h, 12, 1) returning id into tb;
  insert into public.apps (owner_id, name, package_name) values (t, 'Check2', 'check.two');
  insert into public.tables (app_id, owner_id, seats) select id, t, 12 from public.apps where owner_id = t;
  insert into public.table_members (table_id, user_id) values (tb, t);
  assert (select tests from public.host_giving() where user_id = t) = 1, 'giving not counted';
  -- stale seat: 8 days quiet frees it, 6 days doesn't
  update public.table_members set updated_at = now() - interval '6 days' where table_id = tb;
  perform public.release_stale_seats();
  assert exists (select 1 from public.table_members where table_id = tb), 'released too early';
  update public.table_members set updated_at = now() - interval '8 days' where table_id = tb;
  perform public.release_stale_seats();
  assert not exists (select 1 from public.table_members where table_id = tb), 'stale seat kept';
  assert (select filled from public.tables where id = tb) = 0, 'seat not freed';
  -- founder credits
  perform public.grant_credits(t, 6, 'check');
  assert (select credits from public.profiles where id = t) = 18, 'grant failed';
  assert exists (select 1 from cron.job where jobname = 'release-stale-seats'), 'cron job missing';
  raise notice '014 ok';
end $$;
rollback;
