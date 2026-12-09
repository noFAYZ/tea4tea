-- Self-check for 009 (rolls back). Run after 009_demo.sql.
do $$
declare real_u uuid := gen_random_uuid(); demo_u uuid := gen_random_uuid(); a1 uuid; a2 uuid; real_t uuid; demo_t uuid; n int;
begin
  insert into auth.users (id, email) values (real_u, real_u || '@example.com'), (demo_u, demo_u || '@example.com');
  update public.profiles set demo = true where id = demo_u;
  insert into public.apps (owner_id, package_name, name) values (real_u, 'com.example.real009', 'R') returning id into a1;
  insert into public.apps (owner_id, package_name, name) values (demo_u, 'com.example.demo009', 'D') returning id into a2;
  insert into public.tables (app_id, owner_id, seats) values (a1, real_u, 5) returning id into real_t;
  insert into public.tables (app_id, owner_id, seats) values (a2, demo_u, 5) returning id into demo_t;
  set local role authenticated;
  perform set_config('request.jwt.claims', json_build_object('sub', real_u, 'role', 'authenticated')::text, true);
  select count(*) into n from public.tables where id in (real_t, demo_t);
  assert n = 1, 'real user should see only the real table';
  assert not exists (select 1 from public.tables where id = demo_t), 'demo table leaked to a real user';
  perform set_config('request.jwt.claims', json_build_object('sub', demo_u, 'role', 'authenticated')::text, true);
  select count(*) into n from public.tables where id in (real_t, demo_t);
  assert n = 2, 'demo user should see both';
  reset role;
  raise notice '009 check passed';
end $$;
rollback;
