-- 016: readable, app-named table URLs: /tables/lumen-notes instead of /tables/<uuid>.
-- The slug comes from the app's name (before any " - tagline" / ": tagline") (its package name when the name has no latin letters or digits), -2, -3 … when taken.
-- It never changes after the table opens, so shared links keep working.
alter table public.tables add column if not exists slug text unique;

create or replace function public.slug_for(p_app uuid) returns text
language plpgsql security definer set search_path = '' as $$
declare base text; s text; n int := 1;
begin
  select left(coalesce(
           nullif(trim(both '-' from regexp_replace(lower(split_part(regexp_replace(a.name, '\s+[-–—|]\s+|:\s+', '|', 'g'), '|', 1)), '[^a-z0-9]+', '-', 'g')), ''),
           trim(both '-' from regexp_replace(lower(a.package_name), '[^a-z0-9]+', '-', 'g'))), 60)
    into base from public.apps a where a.id = p_app;
  s := base;
  -- ponytail: check-then-insert; two tables for the same app in the same instant → the unique index refuses one, retry works
  while exists (select 1 from public.tables where slug = s) loop n := n + 1; s := base || '-' || n; end loop;
  return s;
end $$;
revoke execute on function public.slug_for from public, anon, authenticated;

create or replace function public.set_table_slug() returns trigger
language plpgsql security definer set search_path = '' as $$
begin new.slug := public.slug_for(new.app_id); return new; end $$;
drop trigger if exists tables_slug on public.tables;
create trigger tables_slug before insert on public.tables for each row execute function public.set_table_slug();

-- Backfill, oldest first so the first table of an app keeps the plain name.
do $$ declare r record; begin
  for r in select id, app_id from public.tables where slug is null order by created_at loop
    update public.tables set slug = public.slug_for(r.app_id) where id = r.id;
  end loop;
end $$;
alter table public.tables alter column slug set not null;
