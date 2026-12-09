-- Self-check for 008 (rolls back). Run after 008_groups.sql.
do $$
declare host uuid := gen_random_uuid(); other uuid := gen_random_uuid(); app uuid; tab uuid;
begin
  insert into auth.users (id, email) values (host, host || '@example.com'), (other, other || '@example.com');
  insert into public.apps (owner_id, package_name, name) values (host, 'com.example.groupcheck', 'G') returning id into app;
  insert into public.tables (app_id, owner_id, seats) values (app, host, 5) returning id into tab;
  perform set_config('request.jwt.claims', json_build_object('sub', host)::text, true);
  assert public.set_table_group(tab, ' My-Testers@GoogleGroups.com ') = 'my-testers@googlegroups.com', 'email';
  assert public.set_table_group(tab, 'https://groups.google.com/g/my-testers/about') = 'my-testers@googlegroups.com', 'link';
  assert public.set_table_group(tab, 'groups.google.com/a/acme.dev/g/qa') = 'qa@acme.dev', 'workspace link';
  assert public.set_table_group(tab, 'qa@acme.dev') = 'qa@acme.dev', 'workspace email';
  assert public.set_table_group(tab, '') is null, 'clear';
  begin perform public.set_table_group(tab, 'not a group'); assert false, 'bad input accepted';
  exception when raise_exception then null; end;
  perform set_config('request.jwt.claims', json_build_object('sub', other)::text, true);
  begin perform public.set_table_group(tab, 'x@googlegroups.com'); assert false, 'non-host allowed';
  exception when raise_exception then null; end;
  raise notice '008 check passed';
end $$;
rollback;
