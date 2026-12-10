-- Self-check for 011 (rolls back). Run after 011_messages.sql.
begin;
do $$
declare host uuid := gen_random_uuid(); tester uuid := gen_random_uuid(); stranger uuid := gen_random_uuid(); app uuid; tab uuid; n int;
begin
  insert into auth.users (id, email) values (host, host || '@example.com'), (tester, tester || '@example.com'), (stranger, stranger || '@example.com');
  insert into public.apps (owner_id, package_name, name) values (host, 'com.example.msgcheck', 'M') returning id into app;
  insert into public.tables (app_id, owner_id, seats) values (app, host, 5) returning id into tab;
  insert into public.table_members (table_id, user_id) values (tab, tester);
  set local role authenticated;

  perform set_config('request.jwt.claims', json_build_object('sub', tester, 'role', 'authenticated')::text, true);
  insert into public.messages (recipient_id, body) values (host, 'Hi, I opted in');
  assert (select sender_id from public.messages where recipient_id = host) = tester, 'sender comes from the session';
  insert into public.contacts (user_id, contact_id) values (tester, host);
  begin insert into public.messages (recipient_id, body) values (stranger, 'spam'); assert false, 'messaged a stranger';
  exception when insufficient_privilege then null; end;
  begin insert into public.contacts (user_id, contact_id) values (tester, stranger); assert false, 'added a stranger';
  exception when insufficient_privilege then null; end;
  begin insert into public.messages (recipient_id, body) values (host, '   '); assert false, 'blank message';
  exception when check_violation then null; end;

  perform set_config('request.jwt.claims', json_build_object('sub', stranger, 'role', 'authenticated')::text, true);
  select count(*) into n from public.messages;
  assert n = 0, 'stranger reads others'' messages';
  begin insert into public.messages (recipient_id, body) values (host, 'hello'); assert false, 'stranger messaged host';
  exception when insufficient_privilege then null; end;

  perform set_config('request.jwt.claims', json_build_object('sub', host, 'role', 'authenticated')::text, true);
  update public.messages set read_at = now() where recipient_id = host;
  assert (select read_at from public.messages where recipient_id = host) is not null, 'recipient marks read';
  begin update public.messages set body = 'edited'; assert false, 'edited a message';
  exception when insufficient_privilege then null; end;
  insert into public.messages (recipient_id, body) values (tester, 'Thanks!');

  reset role;
  raise notice '011 check passed';
end $$;
rollback;
