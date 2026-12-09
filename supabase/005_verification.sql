-- 005: verification via the tea4tea phone app (no self-reporting, no feedback step).
-- Tester flow: joined → installed (phone saw it installed from Google Play; 14-day run going) → verified (+1 credit).
-- Hosts can reject a tester: the seat opens up for someone else (no refund).

-- The Google account testers use on Google Play (hosts add this to their closed-test list). Null = sign-in email.
alter table public.profiles add column play_email text;
grant update (play_email) on public.profiles to authenticated;

alter table public.table_members
  add column streak_start timestamptz, -- start of the current unbroken run with the app installed
  add column last_seen timestamptz;    -- last check-in that saw it installed

-- Self-reported progress no longer counts.
update public.table_members set status = 'joined' where status in ('installed', 'feedback', 'pending');
drop function public.set_member_status(uuid, public.member_status);

-- Linked phones. token_hash = sha256(bearer token); pair_code = one-time code shown on the web, valid 10 minutes.
create table public.devices (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles on delete cascade,
  name text,
  pair_code text unique,
  pair_expires timestamptz,
  token_hash text unique,
  last_seen timestamptz,
  created_at timestamptz not null default now()
);
create index on public.devices (user_id);
alter table public.devices enable row level security;
create policy "users see their own devices" on public.devices for select to authenticated using (user_id = (select auth.uid()));
revoke insert, update, delete on public.devices from anon, authenticated; -- writes go through the server (secret key)

-- Daily check-in from a linked phone: p_installed = packages it found installed by Google Play.
-- A gap over 48h or a missing app restarts the 14 days. Called by the server only (service_role).
create function public.check_in(p_user uuid, p_installed text[])
returns table (table_id uuid, app_name text, package_name text, status public.member_status, days int)
language plpgsql security definer set search_path = '' as $$
declare m record; v_now timestamptz := now(); v_start timestamptz;
begin
  for m in
    select tm.table_id as tid, tm.streak_start, tm.last_seen, a.package_name as pkg
    from public.table_members tm
    join public.tables t on t.id = tm.table_id
    join public.apps a on a.id = t.app_id
    where tm.user_id = p_user and tm.status in ('joined', 'installed')
    for update of tm
  loop
    if m.pkg = any(p_installed) then
      v_start := case when m.streak_start is null or m.last_seen < v_now - interval '48 hours' then v_now else m.streak_start end;
      if v_now - v_start >= interval '14 days' then
        update public.table_members set status = 'verified', streak_start = v_start, last_seen = v_now, updated_at = v_now
          where table_members.table_id = m.tid and user_id = p_user;
        update public.profiles set credits = credits + 1 where id = p_user;
        insert into public.credit_ledger (user_id, delta, reason, table_id) values (p_user, 1, 'verified test', m.tid);
      else
        update public.table_members set status = 'installed', streak_start = v_start, last_seen = v_now, updated_at = v_now
          where table_members.table_id = m.tid and user_id = p_user;
      end if;
    else
      update public.table_members set status = 'joined', streak_start = null, updated_at = v_now
        where table_members.table_id = m.tid and user_id = p_user;
    end if;
  end loop;

  return query
    select tm.table_id, a.name, a.package_name, tm.status,
           coalesce(floor(extract(epoch from v_now - tm.streak_start) / 86400)::int, 0)
    from public.table_members tm
    join public.tables t on t.id = tm.table_id
    join public.apps a on a.id = t.app_id
    where tm.user_id = p_user and tm.status in ('joined', 'installed', 'verified')
    order by tm.joined_at desc;
end $$;

-- Host removes a tester (didn't opt in, gave up, ...). Frees the seat; table row lock prevents races with join_table.
create function public.reject_member(p_table uuid, p_user uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
  perform 1 from public.tables where id = p_table and owner_id = auth.uid() for update;
  if not found then raise exception 'Only the host can do that.'; end if;
  update public.table_members set status = 'rejected', streak_start = null, updated_at = now()
    where table_id = p_table and user_id = p_user and status in ('joined', 'installed');
  if not found then raise exception 'That tester can''t be removed.'; end if;
  update public.tables set filled = filled - 1 where id = p_table;
end $$;

-- Hosts get each tester's Google Play email (rejected testers excluded).
create or replace function public.tester_emails(p_table uuid) returns setof text
language sql stable security definer set search_path = '' as $$
  select coalesce(nullif(p.play_email, ''), u.email)::text
  from public.table_members m
  join public.tables t on t.id = m.table_id
  join public.profiles p on p.id = m.user_id
  join auth.users u on u.id = m.user_id
  where m.table_id = p_table and t.owner_id = auth.uid() and m.status <> 'rejected'
  order by m.joined_at
$$;

revoke execute on function public.check_in, public.reject_member from public, anon, authenticated;
grant execute on function public.check_in to service_role;
grant execute on function public.reject_member to authenticated;
