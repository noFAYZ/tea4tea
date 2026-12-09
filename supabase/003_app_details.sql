-- 003: full description + category on apps; owners may edit category only.
alter table public.apps
  add column description text,
  add column category text;

-- Without this, the default grants + an update policy would let owners rewrite owner_id/package_name.
revoke update on public.apps from authenticated, anon;
grant update (category) on public.apps to authenticated;
create policy "owners set their app category" on public.apps for update to authenticated
  using (owner_id = (select auth.uid())) with check (owner_id = (select auth.uid()));
