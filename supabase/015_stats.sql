-- 015: my_stats(), the numbers behind Settings → Your stats (web and Android), in one call.
create or replace function public.my_stats() returns json
language sql stable security definer set search_path = '' as $$
  with me as (select auth.uid() as id),
  l as (select delta, reason, created_at from public.credit_ledger where user_id = (select id from me)),
  m as (select status from public.table_members where user_id = (select id from me)),
  t as (select id, seats, filled from public.tables where owner_id = (select id from me)),
  tm as (select status from public.table_members where table_id in (select id from t)),
  wk as (select generate_series(date_trunc('week', now()) - interval '7 weeks', date_trunc('week', now()), interval '1 week') as w)
  select json_build_object(
    'credits', (select credits from public.profiles where id = (select id from me)),
    'earned', coalesce((select sum(delta) from l where reason in ('verified test', 'self-reported test')), 0),
    'bonus', coalesce((select sum(delta) from l where delta > 0 and reason not in ('verified test', 'self-reported test')), 0),
    'spent', coalesce((select -sum(delta) from l where delta < 0), 0),
    'tests_verified', (select count(*) from m where status = 'verified'),
    'tests_active', (select count(*) from m where status in ('joined', 'installed')),
    'tables', (select count(*) from t),
    'seats', coalesce((select sum(seats) from t), 0),
    'filled', coalesce((select sum(filled) from t), 0),
    'testers_testing', (select count(*) from tm where status = 'installed'),
    'testers_verified', (select count(*) from tm where status = 'verified'),
    -- last 8 weeks (Monday starts), oldest first: credits in and out
    'weeks', (select json_agg(json_build_object(
        'week', wk.w::date,
        'in', coalesce((select sum(delta) from l where delta > 0 and date_trunc('week', l.created_at) = wk.w), 0),
        'out', coalesce((select -sum(delta) from l where delta < 0 and date_trunc('week', l.created_at) = wk.w), 0)
      ) order by wk.w) from wk)
  )
$$;
revoke execute on function public.my_stats from public, anon;
grant execute on function public.my_stats to authenticated;
