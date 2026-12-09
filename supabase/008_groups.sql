-- 008: a table can name a Google Group. The host adds the group as testers in Play Console once;
-- testers join the group themselves and can opt in right away (no waiting for the host to add their email).
alter table public.tables add column group_email text;

-- Accepts the group's email or its groups.google.com link (stored as the email); '' or null clears it. Host only.
create function public.set_table_group(p_table uuid, p_group text) returns text
language plpgsql security definer set search_path = '' as $$
declare
  v text := lower(btrim(coalesce(p_group, '')));
  m text[];
  email text;
begin
  if v = '' then
    email := null;
  else
    m := regexp_match(v, '^(?:https?://)?groups\.google\.com/(?:a/([a-z0-9.-]+\.[a-z]+)/)?g/([a-z0-9._+-]+)');
    if m is not null then
      email := m[2] || '@' || coalesce(m[1], 'googlegroups.com');
    elsif v ~ '^[a-z0-9._+-]+@[a-z0-9-]+(\.[a-z0-9-]+)*\.[a-z]+$' then
      email := v;
    else
      raise exception 'Enter the group''s email (name@googlegroups.com) or its groups.google.com link';
    end if;
  end if;
  update public.tables set group_email = email where id = p_table and owner_id = (select auth.uid());
  if not found then raise exception 'Only the host can change this table'; end if;
  return email;
end $$;
revoke execute on function public.set_table_group from public, anon;
grant execute on function public.set_table_group to authenticated;
