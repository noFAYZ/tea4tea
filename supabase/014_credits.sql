-- 014: credit rules for launch.
--  · Welcome bonus only for the first 15 real accounts (demo/test accounts *.tea4tea.test don't count).
--  · Hosts' giving (tests they run for others) is public, so Open can rank givers first.
--  · Seats held with no progress for 7 days go back to the table (hourly pg_cron job).
--  · grant_credits(): founder credits by hand, service role only.

-- Spots left in the welcome bonus. Tune the 15 here (and the 12 in handle_new_user).
create or replace function public.welcome_spots_left() returns int
language sql stable security definer set search_path = '' as $$
  select greatest(0, 15 - count(*))::int
  from public.credit_ledger l join auth.users u on u.id = l.user_id
  where l.reason = 'welcome bonus' and u.email not like '%.tea4tea.test'
$$;
revoke execute on function public.welcome_spots_left from public;
grant execute on function public.welcome_spots_left to anon, authenticated;

create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = '' as $$
declare v_bonus int := 0;
begin
  perform pg_advisory_xact_lock(hashtext('welcome bonus')); -- two signups can't both take the last spot
  if coalesce(new.email, '') not like '%.tea4tea.test' and public.welcome_spots_left() > 0 then v_bonus := 12; end if;
  insert into public.profiles (id, display_name, avatar_url, credits)
  values (new.id,
          coalesce(nullif(new.raw_user_meta_data->>'display_name', ''), nullif(new.raw_user_meta_data->>'full_name', ''),
                   nullif(new.raw_user_meta_data->>'name', ''), split_part(new.email, '@', 1)),
          coalesce(new.raw_user_meta_data->>'avatar_url', ''),
          v_bonus);
  if v_bonus > 0 then
    insert into public.credit_ledger (user_id, delta, reason) values (new.id, v_bonus, 'welcome bonus');
  end if;
  return new;
end $$;

-- How much each host gives back: tests in progress plus tests verified in the last 30 days.
-- ponytail: returns every host at once (one call beside the table list); pass ids if hosts reach the thousands.
create or replace function public.host_giving() returns table (user_id uuid, tests int)
language sql stable security definer set search_path = '' as $$
  select m.user_id, count(*)::int
  from public.table_members m
  where m.user_id in (select owner_id from public.tables)
    and (m.status in ('joined', 'installed') or (m.status = 'verified' and m.updated_at > now() - interval '30 days'))
  group by m.user_id
$$;
revoke execute on function public.host_giving from public, anon;
grant execute on function public.host_giving to authenticated;

-- A tester who joined and then went quiet (or uninstalled and didn't come back) frees the seat after 7 days.
-- Any step (group, opt-in, install) or a phone check resets the clock (they bump updated_at).
create or replace function public.release_stale_seats() returns int
language plpgsql security definer set search_path = '' as $$
declare v_n int;
begin
  with gone as (
    delete from public.table_members
    where status = 'joined' and updated_at < now() - interval '7 days'
    returning table_id
  ), per as (select table_id, count(*)::int n from gone group by table_id)
  update public.tables t set filled = greatest(0, t.filled - per.n) from per where t.id = per.table_id;
  get diagnostics v_n = row_count;
  return v_n;
end $$;
revoke execute on function public.release_stale_seats from public, anon, authenticated;

create extension if not exists pg_cron;
select cron.schedule('release-stale-seats', '17 * * * *', 'select public.release_stale_seats()');

-- Founder credits: select public.grant_credits('<user id>', 6, 'early tester thanks');
create or replace function public.grant_credits(p_user uuid, p_amount int, p_reason text) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if p_amount = 0 or coalesce(trim(p_reason), '') = '' then raise exception 'Give an amount and a reason.'; end if;
  update public.profiles set credits = credits + p_amount where id = p_user and credits + p_amount >= 0;
  if not found then raise exception 'No such user, or that would go below zero.'; end if;
  insert into public.credit_ledger (user_id, delta, reason) values (p_user, p_amount, trim(p_reason));
end $$;
revoke execute on function public.grant_credits from public, anon, authenticated;
grant execute on function public.grant_credits to service_role;
