-- 002: richer imported apps, persistent Play Console connection, app removal.

alter table public.apps
  add column icon_url text,
  add column short_description text;

-- Removing an app must not silently wipe tables testers are working on.
alter table public.tables
  drop constraint tables_app_id_fkey,
  add constraint tables_app_id_fkey foreign key (app_id) references public.apps on delete restrict;

create policy "owners remove their apps" on public.apps for delete to authenticated
  using (owner_id = (select auth.uid()));

-- One Google Play connection per user. refresh_token is AES-GCM encrypted by the app.
-- RLS on with no policies + no grants: only the server's secret key can read or write it.
create table public.play_connections (
  user_id uuid primary key references public.profiles on delete cascade,
  google_email text not null,
  refresh_token text not null,
  created_at timestamptz not null default now()
);
alter table public.play_connections enable row level security;
revoke all on public.play_connections from anon, authenticated;
