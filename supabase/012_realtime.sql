-- 012: live chat. Realtime only sends a row to clients whose RLS lets them see it (supabase/011_messages.sql).
alter publication supabase_realtime add table public.messages;
