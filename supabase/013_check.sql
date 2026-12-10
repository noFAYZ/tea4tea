-- Self-check for 013 (rolls back). Run after 013_media.sql.
begin;
do $$
declare host uuid := gen_random_uuid(); tester uuid := gen_random_uuid(); stranger uuid := gen_random_uuid(); app uuid; tab uuid;
begin
  insert into auth.users (id, email) values (host, host || '@example.com'), (tester, tester || '@example.com'), (stranger, stranger || '@example.com');
  insert into public.apps (owner_id, package_name, name) values (host, 'com.example.mediacheck', 'M') returning id into app;
  insert into public.tables (app_id, owner_id, seats) values (app, host, 5) returning id into tab;
  insert into public.table_members (table_id, user_id) values (tab, tester);
  set local role authenticated;
  perform set_config('request.jwt.claims', json_build_object('sub', tester, 'role', 'authenticated')::text, true);

  insert into public.messages (recipient_id, media_path, media_type) values (host, tester || '/' || host || '/a.jpg', 'image');
  assert (select count(*) from public.messages where recipient_id = host and body = '') = 1, 'photo without text';
  begin insert into public.messages (recipient_id, body) values (host, ''); assert false, 'empty message';
  exception when check_violation then null; end;
  begin insert into public.messages (recipient_id, media_path, media_type) values (host, stranger || '/' || host || '/x.jpg', 'image'); assert false, 'someone else''s file';
  exception when insufficient_privilege then null; end;
  begin insert into public.messages (recipient_id, media_path) values (host, tester || '/' || host || '/y.jpg'); assert false, 'path without type';
  exception when check_violation then null; end;

  insert into storage.objects (bucket_id, name, owner_id) values ('chat', tester || '/' || host || '/a.jpg', tester::text);
  begin insert into storage.objects (bucket_id, name) values ('chat', tester || '/' || stranger || '/s.jpg'); assert false, 'upload for a stranger';
  exception when insufficient_privilege then null; end;
  begin insert into storage.objects (bucket_id, name) values ('chat', host || '/' || tester || '/f.jpg'); assert false, 'upload as someone else';
  exception when insufficient_privilege then null; end;

  perform set_config('request.jwt.claims', json_build_object('sub', host, 'role', 'authenticated')::text, true);
  assert (select count(*) from storage.objects where bucket_id = 'chat' and name like tester || '/' || host || '/%') = 1, 'recipient reads the file';
  perform set_config('request.jwt.claims', json_build_object('sub', stranger, 'role', 'authenticated')::text, true);
  assert (select count(*) from storage.objects where bucket_id = 'chat') = 0, 'stranger sees no files';
  raise notice '013 ok';
end $$;
rollback;
