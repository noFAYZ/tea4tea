-- 007: account deletion. The server revokes Google access, calls this, then deletes the auth user
-- (profile, memberships, ledger, devices and the Play connection go with it by cascade).
create function public.delete_account(p_user uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
  -- Seats they hold at other people's tables open up again.
  update public.tables t set filled = t.filled - 1
    from public.table_members m
    where m.table_id = t.id and m.user_id = p_user and m.status in ('joined', 'installed') and t.owner_id <> p_user;
  delete from public.tables where owner_id = p_user; -- their tables (and those tables' members)
  delete from public.apps where owner_id = p_user;
end $$;

revoke execute on function public.delete_account from public, anon, authenticated;
grant execute on function public.delete_account to service_role;
