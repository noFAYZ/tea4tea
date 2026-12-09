-- 009: demo accounts (Play review). Tables hosted by a demo account are visible only to demo accounts,
-- so reviewers get a realistic app while real users never see demo data. Set the flag with the service key only.
alter table public.profiles add column demo boolean not null default false;

create function public.is_demo(p uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select coalesce((select demo from public.profiles where id = p), false)
$$;

drop policy "tables are readable" on public.tables;
create policy "tables are readable" on public.tables for select to authenticated
  using (not public.is_demo(owner_id) or public.is_demo((select auth.uid())));
