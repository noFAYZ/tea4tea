-- 006: testers leave tables; hosts delete tables and apps (with their tables).
-- Refunds cover only seats nobody ever took: a seat that was used (verified, mid-test or removed)
-- isn't refunded, so deleting a table can't turn testing already done into free credits.

-- Tester leaves: frees their seat. Verified testers stay (the seat did its job).
create function public.leave_table(p_table uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare v_status public.member_status;
begin
  perform 1 from public.tables where id = p_table for update; -- same lock as join_table/reject_member
  delete from public.table_members where table_id = p_table and user_id = auth.uid() and status <> 'verified'
    returning status into v_status;
  if not found then raise exception 'You can''t leave this table.'; end if;
  if v_status in ('joined', 'installed') then -- a removed tester's seat was already freed
    update public.tables set filled = filled - 1 where id = p_table;
  end if;
end $$;

-- Host deletes a table: never-taken seats come back as credits; members go with it (cascade).
create function public.delete_table(p_table uuid) returns int
language plpgsql security definer set search_path = '' as $$
declare v_uid uuid := auth.uid(); t public.tables; v_refund int;
begin
  select * into t from public.tables where id = p_table and owner_id = v_uid for update;
  if not found then raise exception 'Only the host can delete this table.'; end if;
  v_refund := t.seats - (select count(*) from public.table_members where table_id = p_table);
  if v_refund > 0 then
    update public.profiles set credits = credits + v_refund where id = v_uid;
    insert into public.credit_ledger (user_id, delta, reason, table_id) values (v_uid, v_refund, 'deleted table refund', p_table);
  end if;
  delete from public.tables where id = p_table;
  return v_refund;
end $$;

-- Host removes an app: deletes its tables (refunding as above), then the app. Returns credits refunded.
create function public.delete_app(p_app uuid) returns int
language plpgsql security definer set search_path = '' as $$
declare v_total int := 0; v_id uuid;
begin
  perform 1 from public.apps where id = p_app and owner_id = auth.uid() for update;
  if not found then raise exception 'You can only remove your own apps.'; end if;
  for v_id in select id from public.tables where app_id = p_app loop
    v_total := v_total + public.delete_table(v_id);
  end loop;
  delete from public.apps where id = p_app;
  return v_total;
end $$;

revoke execute on function public.leave_table, public.delete_table, public.delete_app from public, anon;
grant execute on function public.leave_table, public.delete_table, public.delete_app to authenticated;
