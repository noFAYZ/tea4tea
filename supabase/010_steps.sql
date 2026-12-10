-- 010: testers report their own sub-steps, so the Android app is optional.
-- Get access = join the group (if the table has one) → opt in → install. Each is tracked per tester.
-- Install starts the 14 days. With the app, phone check-ins keep confirming it (and reset it if it's gone);
-- without it, the tester claims the credit after 14 days. Hosts see who self-reported and can remove them.

alter table public.table_members
  add column group_at timestamptz, -- tester says they joined the host's Google Group
  add column optin_at timestamptz; -- tester says they opted in on Google Play

-- p_step: group | optin | install. p_done = false undoes it (undoing install restarts the 14 days).
create function public.set_step(p_table uuid, p_step text, p_done boolean) returns void
language plpgsql security definer set search_path = '' as $$
declare v_at timestamptz := case when p_done then now() end;
begin
  if p_step = 'group' then
    update public.table_members set group_at = v_at, updated_at = now()
      where table_id = p_table and user_id = auth.uid() and status in ('joined', 'installed');
  elsif p_step = 'optin' then
    update public.table_members set optin_at = v_at, updated_at = now()
      where table_id = p_table and user_id = auth.uid() and status in ('joined', 'installed');
  elsif p_step = 'install' and p_done then
    -- last_seen stays null: a phone's first check-in then keeps this start date (see check_in).
    update public.table_members set status = 'installed', streak_start = now(), last_seen = null,
        optin_at = coalesce(optin_at, now()), updated_at = now()
      where table_id = p_table and user_id = auth.uid() and status = 'joined';
  elsif p_step = 'install' then
    update public.table_members set status = 'joined', streak_start = null, last_seen = null, updated_at = now()
      where table_id = p_table and user_id = auth.uid() and status = 'installed';
  else
    raise exception 'Unknown step.';
  end if;
  if not found then raise exception 'That step can''t be changed now.'; end if;
end $$;

-- 14 days after install → verified, +1 credit. If a phone is checking, it must have seen it in the last 48h.
create function public.claim_credit(p_table uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare v_uid uuid := auth.uid();
begin
  update public.table_members set status = 'verified', updated_at = now()
    where table_id = p_table and user_id = v_uid and status = 'installed'
      and streak_start <= now() - interval '14 days'
      and (last_seen is null or last_seen >= now() - interval '48 hours');
  if not found then raise exception 'Not yet: keep it installed for 14 days.'; end if;
  update public.profiles set credits = credits + 1 where id = v_uid;
  insert into public.credit_ledger (user_id, delta, reason, table_id) values (v_uid, 1, 'self-reported test', p_table);
end $$;

revoke execute on function public.set_step, public.claim_credit from public, anon;
grant execute on function public.set_step, public.claim_credit to authenticated;
