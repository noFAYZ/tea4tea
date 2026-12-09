-- tea4tea schema. Run once in Supabase Dashboard → SQL Editor.
-- Clients can only READ through RLS; every write that touches credits or seats goes through the
-- security-definer functions below, which check the rules and run in a single transaction.

-- ── Tables ──────────────────────────────────────────────────────────────────
create table public.profiles (
  id uuid primary key references auth.users on delete cascade,
  display_name text not null default '',
  avatar_url text not null default '',
  credits int not null default 0 check (credits >= 0),
  created_at timestamptz not null default now()
);

create table public.apps (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references public.profiles on delete cascade,
  platform text not null default 'android' check (platform in ('android', 'ios', 'windows', 'macos', 'web')),
  package_name text not null,
  name text not null,
  created_at timestamptz not null default now(),
  unique (platform, package_name) -- one listing per app; import via Google Play proves ownership
);

create table public.tables (
  id uuid primary key default gen_random_uuid(),
  app_id uuid not null references public.apps on delete cascade,
  owner_id uuid not null references public.profiles on delete cascade,
  seats int not null check (seats between 5 and 50),
  filled int not null default 0 check (filled between 0 and seats),
  notes text check (char_length(notes) <= 280),
  created_at timestamptz not null default now()
);
create index on public.tables (created_at desc);

create type public.member_status as enum ('joined', 'installed', 'feedback', 'pending', 'verified', 'rejected');

create table public.table_members (
  table_id uuid not null references public.tables on delete cascade,
  user_id uuid not null references public.profiles on delete cascade,
  status public.member_status not null default 'joined',
  joined_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  primary key (table_id, user_id)
);
create index on public.table_members (user_id);

-- Every credit change is recorded here (audit trail for the verification step later).
create table public.credit_ledger (
  id bigint generated always as identity primary key,
  user_id uuid not null references public.profiles on delete cascade,
  delta int not null,
  reason text not null,
  table_id uuid references public.tables on delete set null,
  created_at timestamptz not null default now()
);

-- ── Row level security: read-only for clients ──────────────────────────────
alter table public.profiles enable row level security;
alter table public.apps enable row level security;
alter table public.tables enable row level security;
alter table public.table_members enable row level security;
alter table public.credit_ledger enable row level security;

create policy "profiles are readable" on public.profiles for select to authenticated using (true);
create policy "users update their own profile" on public.profiles for update to authenticated
  using (id = (select auth.uid())) with check (id = (select auth.uid()));
revoke update on public.profiles from authenticated, anon;
grant update (display_name, avatar_url) on public.profiles to authenticated; -- never credits

create policy "apps are readable" on public.apps for select to authenticated using (true);
create policy "tables are readable" on public.tables for select to authenticated using (true);
create policy "members visible to themselves and the host" on public.table_members for select to authenticated
  using (user_id = (select auth.uid())
         or exists (select 1 from public.tables t where t.id = table_id and t.owner_id = (select auth.uid())));
create policy "users see their own ledger" on public.credit_ledger for select to authenticated
  using (user_id = (select auth.uid()));

-- ── New users: profile + welcome credits ───────────────────────────────────
-- Welcome bonus = 12 credits, enough to host one minimum Google Play closed test. Change both 12s to tune.
create function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  insert into public.profiles (id, display_name, avatar_url, credits)
  values (new.id,
          coalesce(nullif(new.raw_user_meta_data->>'display_name', ''), nullif(new.raw_user_meta_data->>'full_name', ''),
                   nullif(new.raw_user_meta_data->>'name', ''), split_part(new.email, '@', 1)),
          coalesce(new.raw_user_meta_data->>'avatar_url', ''),
          12);
  insert into public.credit_ledger (user_id, delta, reason) values (new.id, 12, 'welcome bonus');
  return new;
end $$;

create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();

-- Backfill users who signed up before this schema existed.
with ins as (
  insert into public.profiles (id, display_name, avatar_url, credits)
  select id,
         coalesce(nullif(raw_user_meta_data->>'display_name', ''), nullif(raw_user_meta_data->>'full_name', ''),
                  nullif(raw_user_meta_data->>'name', ''), split_part(email, '@', 1)),
         coalesce(raw_user_meta_data->>'avatar_url', ''), 12
  from auth.users
  on conflict (id) do nothing
  returning id
)
insert into public.credit_ledger (user_id, delta, reason) select id, 12, 'welcome bonus' from ins;

-- ── Actions (RPC) ──────────────────────────────────────────────────────────
-- Host a table: 1 seat = 1 credit, deducted atomically.
create function public.create_table(p_app uuid, p_seats int, p_notes text) returns uuid
language plpgsql security definer set search_path = '' as $$
declare v_uid uuid := auth.uid(); v_id uuid;
begin
  if v_uid is null then raise exception 'Please sign in again.'; end if;
  if p_seats is null or p_seats not between 5 and 50 then raise exception 'Seats must be between 5 and 50.'; end if;
  if not exists (select 1 from public.apps where id = p_app and owner_id = v_uid) then
    raise exception 'You can only host tables for your own apps.';
  end if;
  update public.profiles set credits = credits - p_seats where id = v_uid and credits >= p_seats;
  if not found then raise exception 'Not enough credits. Test an app to earn more.'; end if;
  insert into public.tables (app_id, owner_id, seats, notes)
  values (p_app, v_uid, p_seats, nullif(trim(p_notes), ''))
  returning id into v_id;
  insert into public.credit_ledger (user_id, delta, reason, table_id) values (v_uid, -p_seats, 'hosted table', v_id);
  return v_id;
end $$;

-- Take a seat. Row lock on the table prevents overbooking.
create function public.join_table(p_table uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare v_uid uuid := auth.uid(); t public.tables;
begin
  if v_uid is null then raise exception 'Please sign in again.'; end if;
  select * into t from public.tables where id = p_table for update;
  if not found then raise exception 'Table not found.'; end if;
  if t.owner_id = v_uid then raise exception 'You can''t join your own table.'; end if;
  if t.filled >= t.seats then raise exception 'This table is full.'; end if;
  insert into public.table_members (table_id, user_id) values (p_table, v_uid) on conflict do nothing;
  if not found then raise exception 'You already joined this table.'; end if;
  update public.tables set filled = filled + 1 where id = p_table;
end $$;

-- Tester progress: joined → installed → feedback → pending ("mark complete").
-- pending → verified/rejected (+1 credit) is the verification step, done server-side later.
create function public.set_member_status(p_table uuid, p_status public.member_status) returns void
language plpgsql security definer set search_path = '' as $$
begin
  update public.table_members set status = p_status, updated_at = now()
  where table_id = p_table and user_id = auth.uid()
    and status = case p_status when 'installed' then 'joined'::public.member_status
                               when 'feedback' then 'installed'::public.member_status
                               when 'pending' then 'feedback'::public.member_status end;
  if not found then raise exception 'That step isn''t available yet.'; end if;
end $$;

-- Hosts need testers' Google emails to add them to the Play Console closed-test list.
create function public.tester_emails(p_table uuid) returns setof text
language sql stable security definer set search_path = '' as $$
  select u.email::text
  from public.table_members m
  join public.tables t on t.id = m.table_id
  join auth.users u on u.id = m.user_id
  where m.table_id = p_table and t.owner_id = auth.uid()
  order by m.joined_at
$$;

revoke execute on function public.create_table, public.join_table, public.set_member_status, public.tester_emails from public, anon;
grant execute on function public.create_table, public.join_table, public.set_member_status, public.tester_emails to authenticated;
