-- Self-check for 016, rolled back.
begin;
do $$
declare u uuid := gen_random_uuid(); a uuid; b uuid; s1 text; s2 text; s3 text;
begin
  insert into auth.users (id, email, raw_user_meta_data) values (u, 'slug@x.tea4tea.test', '{}');
  insert into public.apps (owner_id, name, package_name) values (u, 'Zzq Slug Test! - Your daily tagline', 'com.zzq.slugtest') returning id into a;
  insert into public.apps (owner_id, name, package_name) values (u, 'テスト', 'com.zzq.kana') returning id into b;
  insert into public.tables (app_id, owner_id, seats) values (a, u, 12) returning slug into s1;
  insert into public.tables (app_id, owner_id, seats) values (a, u, 12) returning slug into s2;
  insert into public.tables (app_id, owner_id, seats) values (b, u, 12) returning slug into s3;
  assert s1 = 'zzq-slug-test', s1;
  assert s2 = 'zzq-slug-test-2', s2;
  assert s3 = 'com-zzq-kana', s3;
  assert not exists (select 1 from public.tables where slug is null), 'unslugged table';
  raise notice '016 ok';
end $$;
rollback;
