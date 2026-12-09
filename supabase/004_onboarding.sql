-- 004: onboarding completion flag (null = show /welcome).
alter table public.profiles add column onboarded_at timestamptz;
grant update (onboarded_at) on public.profiles to authenticated;
