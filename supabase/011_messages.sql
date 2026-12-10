-- 011: contacts and direct messages.
-- You can reach people you share a table with (host ↔ tester), anyone who wrote to you, and your contacts.
-- Contacts can only be added from the first two, so nobody can be messaged out of the blue.

create table public.contacts (
  user_id uuid not null references public.profiles on delete cascade,
  contact_id uuid not null references public.profiles on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, contact_id),
  check (user_id <> contact_id)
);

create table public.messages (
  id bigint generated always as identity primary key,
  sender_id uuid not null references public.profiles on delete cascade,
  recipient_id uuid not null references public.profiles on delete cascade,
  body text not null check (length(btrim(body)) between 1 and 2000),
  read_at timestamptz,
  created_at timestamptz not null default now(),
  check (sender_id <> recipient_id)
);
create index on public.messages (recipient_id, created_at desc);
create index on public.messages (sender_id, created_at desc);

-- Host ↔ tester on some table, or they wrote to me. Security definer: it looks past the members RLS.
create function public.related(p_other uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.tables t join public.table_members m on m.table_id = t.id
    where (t.owner_id = (select auth.uid()) and m.user_id = p_other) or (t.owner_id = p_other and m.user_id = (select auth.uid()))
  ) or exists (
    select 1 from public.messages where sender_id = p_other and recipient_id = (select auth.uid())
  )
$$;
revoke execute on function public.related from public, anon;
grant execute on function public.related to authenticated;

alter table public.contacts enable row level security;
alter table public.messages enable row level security;
revoke all on public.contacts, public.messages from anon, authenticated;

grant select, insert, delete on public.contacts to authenticated;
create policy "own contacts" on public.contacts for select to authenticated using (user_id = (select auth.uid()));
create policy "add someone you know" on public.contacts for insert to authenticated
  with check (user_id = (select auth.uid()) and public.related(contact_id));
create policy "remove own contacts" on public.contacts for delete to authenticated using (user_id = (select auth.uid()));

grant select, insert (recipient_id, body), update (read_at) on public.messages to authenticated;
-- sender_id comes from the column default, so it can't be forged.
alter table public.messages alter column sender_id set default auth.uid();
create policy "my conversations" on public.messages for select to authenticated
  using ((select auth.uid()) in (sender_id, recipient_id));
create policy "write to someone you know" on public.messages for insert to authenticated
  with check (
    sender_id = (select auth.uid()) and read_at is null
    and (public.related(recipient_id) or exists (select 1 from public.contacts c where c.user_id = (select auth.uid()) and c.contact_id = recipient_id))
  );
create policy "recipient marks read" on public.messages for update to authenticated
  using (recipient_id = (select auth.uid())) with check (recipient_id = (select auth.uid()));
