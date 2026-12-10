-- Self-check for 015, rolled back.
begin;
do $$
declare u uuid := gen_random_uuid(); s json;
begin
  insert into auth.users (id, email, raw_user_meta_data) values (u, 'stats@x.tea4tea.test', '{}');
  perform set_config('request.jwt.claims', json_build_object('sub', u)::text, true);
  insert into public.credit_ledger (user_id, delta, reason) values (u, 3, 'verified test'), (u, 6, 'early tester thanks'), (u, -5, 'hosted table');
  s := public.my_stats();
  assert (s->>'earned')::int = 3 and (s->>'bonus')::int = 6 and (s->>'spent')::int = 5, 'totals wrong: ' || s::text;
  assert json_array_length(s->'weeks') = 8, 'expected 8 weeks';
  assert (s->'weeks'->7->>'in')::int = 9 and (s->'weeks'->7->>'out')::int = 5, 'this week wrong: ' || (s->'weeks'->7)::text;
  raise notice '015 ok';
end $$;
rollback;
