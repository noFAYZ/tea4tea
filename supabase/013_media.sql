-- 013: photos and videos in chat. A message can carry one file from the private "chat" bucket, stored at
-- {sender}/{recipient}/{random}.{ext}. Only the two people in that conversation can read it, and only someone
-- allowed to message the recipient (supabase/011_messages.sql) can upload for them.

alter table public.messages
  add column media_path text,
  add column media_type text check (media_type in ('image', 'video')),
  drop constraint messages_body_check,
  add constraint messages_body_check check (length(body) <= 2000 and (length(btrim(body)) > 0 or media_path is not null)),
  add constraint messages_media_pair check ((media_path is null) = (media_type is null));
alter table public.messages alter column body set default '';
grant insert (recipient_id, body, media_path, media_type) on public.messages to authenticated;

-- Same rule as before, plus: an attached file must be the sender's own upload for this recipient.
drop policy "write to someone you know" on public.messages;
create policy "write to someone you know" on public.messages for insert to authenticated
  with check (
    sender_id = (select auth.uid()) and read_at is null
    and (public.related(recipient_id) or exists (select 1 from public.contacts c where c.user_id = (select auth.uid()) and c.contact_id = recipient_id))
    and (media_path is null or media_path like sender_id::text || '/' || recipient_id::text || '/%')
  );

-- 50 MB per file (Supabase's free-plan upload cap).
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('chat', 'chat', false, 52428800,
  array['image/jpeg', 'image/png', 'image/webp', 'image/gif', 'image/heic', 'image/heif', 'video/mp4', 'video/webm', 'video/quicktime', 'video/3gpp'])
on conflict (id) do nothing;

create policy "chat files: upload to someone you may message" on storage.objects for insert to authenticated
  with check (
    bucket_id = 'chat' and (storage.foldername(name))[1] = (select auth.uid())::text
    and (public.related(((storage.foldername(name))[2])::uuid)
      or exists (select 1 from public.contacts c where c.user_id = (select auth.uid()) and c.contact_id::text = (storage.foldername(name))[2]))
  );
create policy "chat files: the two people in the chat" on storage.objects for select to authenticated
  using (bucket_id = 'chat' and (select auth.uid())::text in ((storage.foldername(name))[1], (storage.foldername(name))[2]));
-- ponytail: files outlive deleted accounts and messages; sweep storage for paths of missing users if that grows.
