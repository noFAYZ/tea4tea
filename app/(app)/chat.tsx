'use client'
import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from 'react'
import Link from 'next/link'
import { Avatar } from '@/app/brand'
import { Icon } from '@/app/icons'
import { browserClient } from '@/utils/supabase/client'

// Floating chat dock (bottom right; full screen on phones). Talks to Supabase from the browser with the user's own
// session, so the RLS in supabase/011_messages.sql decides who can read and write; new messages arrive over Realtime.

type Person = { id: string; display_name: string; avatar_url: string }
type Message = { id: number; sender_id: string; recipient_id: string; body: string; created_at: string; read_at: string | null; media_path: string | null; media_type: 'image' | 'video' | null }
type Inbox = { conversations: { person: Person; last: Message; unread: number }[]; contacts: Person[] }
type Shared = { id: string; slug: string; app: { name: string; icon_url: string | null }; mine: boolean; status: string; streak: string | null }
type Thread = { person: Person; messages: Message[]; isContact: boolean; canWrite: boolean; tables: Shared[] }

// ── Tiny store shared by the dock, the nav button and every Message button ──
// peek: the newest message, shown in the floating button for a few seconds.
let state = { open: false, with: null as string | null, unread: 0, peek: null as { from: Person; text: string } | null }
const listeners = new Set<() => void>()
const set = (p: Partial<typeof state>) => { state = { ...state, ...p }; listeners.forEach(f => f()) }
const useChat = () => useSyncExternalStore(f => { listeners.add(f); return () => listeners.delete(f) }, () => state, () => state)
const openChat = (id: string | null = null) => set({ open: true, with: id, peek: null })

export function ChatButton({ to, name, compact }: { to: string; name: string; compact?: boolean }) {
  return compact
    ? <button type="button" className="info-btn" aria-label={`Message ${name}`} title="Message" onClick={() => openChat(to)}><Icon name="chat" size={20} /></button>
    : <md-outlined-button type="button" has-icon onClick={() => openChat(to)}><Icon slot="icon" name="chat" size={18} />Message</md-outlined-button>
}

/** Floating Messages button; shows the unread count, and a new message (who + what) for a few seconds. */
export function ChatFab() {
  const { open, unread, peek } = useChat()
  useEffect(() => {
    if (!peek) return
    const t = setTimeout(() => set({ peek: null }), 6000)
    return () => clearTimeout(t)
  }, [peek])
  if (open) return null
  const badge = unread > 0 && <b className="badge" aria-label={`${unread} unread`}>{unread > 99 ? '99+' : unread}</b>
  return peek ? (
    <button type="button" key={peek.text} className="fab chat-fab peek" aria-controls="chat" aria-expanded={false} onClick={() => openChat(peek.from.id)}>
      <Avatar user={face(peek.from)} size={32} />
      <span className="grow"><strong>{peek.from.display_name}</strong><small>{peek.text}</small></span>
      {badge}
    </button>
  ) : (
    <button type="button" className="fab chat-fab" aria-controls="chat" aria-expanded={false} onClick={() => openChat()}>
      <Icon name="chat" size={22} />
      <span>Messages</span>
      {badge}
    </button>
  )
}

const sb = () => browserClient()

// ── Photos and videos: private bucket "chat" (supabase/013_media.sql), shown through signed links ──
const MAX_FILE = 50 * 1024 * 1024
const MAX_FILES = 10 // per send
const signed = new Map<string, string>() // ponytail: links last a day and the map lives as long as the tab; re-sign on expiry if tabs stay open that long
async function sign(paths: string[]) {
  const todo = [...new Set(paths)].filter(p => !signed.has(p))
  if (!todo.length) return
  const { data } = await sb().storage.from('chat').createSignedUrls(todo, 86_400)
  for (const d of data ?? []) if (d.signedUrl && d.path) signed.set(d.path, d.signedUrl)
}
/** "Photo" / "Video" when a message is only a file (inbox preview). */
const preview = (m: Message) => m.body || (m.media_type === 'video' ? 'Video' : m.media_type ? 'Photo' : '')
const face = (p: Person) => ({ name: p.display_name || '?', picture: p.avatar_url })
const unknown = (id: string): Person => ({ id, display_name: 'Someone', avatar_url: '' })

/** A new message to me: it peeks out of the floating button, and becomes a system notification when this tab
 *  isn't in front (click opens the chat). */
async function notify(m: Message) {
  const { data } = await sb().from('profiles').select('id, display_name, avatar_url').eq('id', m.sender_id).maybeSingle()
  const from = (data as Person | null) ?? unknown(m.sender_id)
  set({ peek: { from, text: preview(m) } })
  if (typeof Notification === 'undefined' || Notification.permission !== 'granted' || (document.visibilityState === 'visible' && document.hasFocus())) return
  // Same tag per person: several open tabs (or several messages) replace one notification instead of stacking.
  const n = new Notification(from.display_name, { body: preview(m), icon: from.avatar_url || '/icon.png', tag: `chat-${m.sender_id}` })
  n.onclick = () => { window.focus(); openChat(m.sender_id); n.close() }
}

async function countUnread(me: string) {
  const { count } = await sb().from('messages').select('id', { count: 'exact', head: true }).eq('recipient_id', me).is('read_at', null)
  set({ unread: count ?? 0 })
}

// ponytail: groups my latest 500 messages in the browser; a SQL view when inboxes get that big.
async function loadInbox(me: string): Promise<Inbox> {
  const [msgs, contacts] = await Promise.all([
    sb().from('messages').select('*').order('created_at', { ascending: false }).limit(500),
    sb().from('contacts').select('contact_id').order('created_at'),
  ])
  if (msgs.error) throw msgs.error
  const convos = new Map<string, { last: Message; unread: number }>()
  for (const m of msgs.data as Message[]) {
    const other = m.sender_id === me ? m.recipient_id : m.sender_id
    const c = convos.get(other) ?? convos.set(other, { last: m, unread: 0 }).get(other)!
    if (m.recipient_id === me && !m.read_at) c.unread++
  }
  const contactIds = ((contacts.data ?? []) as { contact_id: string }[]).map(c => c.contact_id)
  const ids: string[] = [...new Set([...convos.keys(), ...contactIds])]
  const { data } = ids.length ? await sb().from('profiles').select('id, display_name, avatar_url').in('id', ids) : { data: [] }
  const byId = new Map(((data ?? []) as Person[]).map(p => [p.id, p]))
  return {
    conversations: [...convos].map(([id, c]) => ({ person: byId.get(id) ?? unknown(id), ...c })),
    contacts: contactIds.map(id => byId.get(id) ?? unknown(id)),
  }
}

// Tables that tie the two of you: theirs that you joined, and yours that they joined (RLS shows both).
const SHARED = 'status, streak_start, table:tables!inner(id, slug, owner_id, app:apps(name, icon_url))'
type SharedRow = { status: string; streak_start: string | null; table: { id: string; slug: string; owner_id: string; app: Shared['app'] } }

async function loadThread(me: string, other: string): Promise<Thread> {
  const [person, msgs, contact, reach, joinedTheirs, joinedMine] = await Promise.all([
    sb().from('profiles').select('id, display_name, avatar_url').eq('id', other).maybeSingle(),
    sb().from('messages').select('*')
      .or(`and(sender_id.eq.${me},recipient_id.eq.${other}),and(sender_id.eq.${other},recipient_id.eq.${me})`)
      .order('created_at', { ascending: false }).limit(200),
    sb().from('contacts').select('contact_id').eq('contact_id', other).maybeSingle(),
    sb().rpc('related', { p_other: other }),
    sb().from('table_members').select(SHARED).eq('user_id', me).eq('table.owner_id', other),
    sb().from('table_members').select(SHARED).eq('user_id', other).eq('table.owner_id', me),
  ])
  if (msgs.error) throw msgs.error
  const messages = (msgs.data as Message[]).reverse()
  await sign(messages.flatMap(m => m.media_path ? [m.media_path] : []))
  if (messages.some(m => m.recipient_id === me && !m.read_at)) {
    await sb().from('messages').update({ read_at: new Date().toISOString() }).eq('sender_id', other).eq('recipient_id', me).is('read_at', null)
    await countUnread(me)
  }
  const shared = (rows: unknown, mine: boolean) => ((rows ?? []) as SharedRow[]).map(r => ({ id: r.table.id, slug: r.table.slug, app: r.table.app, mine, status: r.status, streak: r.streak_start }))
  return {
    person: (person.data as Person) ?? unknown(other), messages, isContact: !!contact.data, canWrite: !!contact.data || !!reach.data,
    tables: [...shared(joinedMine.data, true), ...shared(joinedTheirs.data, false)],
  }
}

export function ChatDock({ me, unread }: { me: string; unread: number }) {
  const { open, with: other } = useChat()
  const [inbox, setInbox] = useState<Inbox | null>(null)
  const [thread, setThread] = useState<Thread | null>(null)
  const [error, setError] = useState('')
  const [version, setVersion] = useState(0) // bumped by Realtime (and after sending) to reload what's on screen
  const [query, setQuery] = useState('')
  const [showContacts, setShowContacts] = useState(false) // left column: chats, or your contacts
  const [perm, setPerm] = useState(() => typeof Notification === 'undefined' ? 'denied' : Notification.permission)
  const [viewing, setViewing] = useState<string | null>(null) // photo open in the viewer

  useEffect(() => set({ unread }), [unread])

  // Live over Realtime: messages both ways (mine from my other devices too) land in the open chat as they arrive,
  // and "Seen" follows read receipts. After a dropped socket (sleep, offline) or a tab coming back, reload so nothing is missed.
  // The session token must be on the socket before joining, or RLS treats us as anonymous and sends nothing.
  useEffect(() => {
    let ch: ReturnType<ReturnType<typeof sb>['channel']> | undefined, dead = false, joined = false
    const resync = () => { setVersion(v => v + 1); countUnread(me) }
    const arrived = async (m: Message) => {
      const them = m.sender_id === me ? m.recipient_id : m.sender_id
      const incoming = m.recipient_id === me
      if (m.media_path) await sign([m.media_path])
      if (incoming && state.open && state.with === them && document.visibilityState === 'visible') {
        m = { ...m, read_at: new Date().toISOString() } // on screen: read now
        sb().from('messages').update({ read_at: m.read_at }).eq('id', m.id).then(() => {})
      }
      setThread(t => t && t.person.id === them && !t.messages.some(x => x.id === m.id) ? { ...t, messages: [...t.messages, m] } : t)
      if (state.open) loadInbox(me).then(setInbox).catch(() => {})
      if (incoming && !m.read_at) { countUnread(me); notify(m) }
    }
    const seen = (m: Message) => setThread(t => t && { ...t, messages: t.messages.map(x => x.id === m.id ? { ...x, read_at: m.read_at } : x) })
    sb().auth.getSession().then(async ({ data }: { data: { session: { access_token: string } | null } }) => {
      if (dead || !data.session) return
      await sb().realtime.setAuth(data.session.access_token)
      const rows = { schema: 'public', table: 'messages' }
      ch = sb().channel(`chat:${me}`)
        .on('postgres_changes', { ...rows, event: 'INSERT', filter: `recipient_id=eq.${me}` }, (p: { new: Message }) => arrived(p.new))
        .on('postgres_changes', { ...rows, event: 'INSERT', filter: `sender_id=eq.${me}` }, (p: { new: Message }) => arrived(p.new))
        .on('postgres_changes', { ...rows, event: 'UPDATE', filter: `sender_id=eq.${me}` }, (p: { new: Message }) => seen(p.new))
        .subscribe((status: string) => { if (status === 'SUBSCRIBED') { if (joined) resync(); joined = true } })
    })
    const wake = () => { if (document.visibilityState === 'visible') resync() }
    document.addEventListener('visibilitychange', wake)
    window.addEventListener('online', resync)
    return () => {
      dead = true; if (ch) sb().removeChannel(ch)
      document.removeEventListener('visibilitychange', wake); window.removeEventListener('online', resync)
    }
  }, [me])

  useEffect(() => {
    if (!open) return
    let live = true
    setError('')
    // Thread first: opening it marks messages read, which the list should already reflect.
    ;(async () => {
      try {
        if (other) { const t = await loadThread(me, other); if (live) setThread(t) } else await countUnread(me)
        const i = await loadInbox(me); if (live) setInbox(i)
      } catch (e) { if (live) setError((e as Error).message ?? 'Couldn’t load messages.') }
    })()
    return () => { live = false }
  }, [open, other, me, version])

  useEffect(() => {
    if (!open) return
    // Esc in the photo viewer (or another dialog) closes just that.
    const esc = (e: KeyboardEvent) => { if (e.key === 'Escape' && !document.querySelector('dialog[open]')) set({ open: false }) }
    document.addEventListener('keydown', esc)
    return () => document.removeEventListener('keydown', esc)
  }, [open])

  /** One message per file, the text going with the last one (as in other chat apps). Returns null when all
   *  went; otherwise the files still to send, and the composer keeps them and the text. */
  const send = useCallback(async (body: string, files: File[]) => {
    if (!other) return files
    setError('')
    if (files.some(f => !/^(image|video)\//.test(f.type))) { setError('Send photos or videos.'); return files }
    if (files.some(f => f.size > MAX_FILE)) { setError('Files can be up to 50 MB each.'); return files }
    const refused = 'You can only message people you share a table with.'
    const jobs = files.length ? files : [null]
    for (let i = 0; i < jobs.length; i++) {
      const file = jobs[i]
      let media: { media_path: string; media_type: 'image' | 'video' } | null = null
      if (file) {
        const kind = file.type.startsWith('video/') ? 'video' : 'image'
        const path = `${me}/${other}/${crypto.randomUUID()}.${file.name.split('.').pop()?.toLowerCase() || (kind === 'video' ? 'mp4' : 'jpg')}`
        const up = await sb().storage.from('chat').upload(path, file, { contentType: file.type })
        if (up.error) { setError(/row-level security/.test(up.error.message) ? refused : up.error.message || 'Couldn’t upload the file.'); return files.slice(i) }
        media = { media_path: path, media_type: kind }
      }
      const { data, error } = await sb().from('messages').insert({ recipient_id: other, body: i === jobs.length - 1 ? body : '', ...media }).select().single()
      if (error) {
        if (media) sb().storage.from('chat').remove([media.media_path]) // don't leave an orphan behind
        setError(error.code === '42501' ? refused : error.message ?? 'Couldn’t send. Try again.')
        return files.slice(i)
      }
      if (media) await sign([media.media_path])
      setThread(t => t && !t.messages.some(x => x.id === data.id) ? { ...t, messages: [...t.messages, data as Message] } : t) // Realtime may have added it already
    }
    loadInbox(me).then(setInbox).catch(() => {}) // move this chat to the top
    return null
  }, [other, me])

  const toggleContact = async () => {
    if (!thread) return
    const q = thread.isContact
      ? sb().from('contacts').delete().eq('user_id', me).eq('contact_id', thread.person.id)
      : sb().from('contacts').insert({ user_id: me, contact_id: thread.person.id })
    const { error } = await q
    if (error) setError(error.message)
    else { setThread({ ...thread, isContact: !thread.isContact }); loadInbox(me).then(setInbox).catch(() => {}) }
  }

  if (!open) return null
  const t = other && thread?.person.id === other ? thread : null
  const match = (p: Person) => p.display_name.toLowerCase().includes(query.trim().toLowerCase())
  const chats = inbox?.conversations.filter(c => match(c.person)) ?? []
  const contacts = inbox?.contacts.filter(match) ?? []
  const close = <button type="button" className="info-btn" aria-label="Close messages" onClick={() => set({ open: false })}><Icon name="close" size={20} /></button>

  return (
    <section id="chat" className={`chat${other ? ' has-thread' : ''}`} role="dialog" aria-label="Messages">
      <aside className="chat-side">
        <header className="chat-head">
          <strong className="chat-title">{showContacts ? 'Contacts' : 'Messages'}</strong>
          <button type="button" className={`info-btn${showContacts ? ' on' : ''}`} aria-pressed={showContacts}
            aria-label="Contacts" title="Contacts" onClick={() => setShowContacts(v => !v)}>
            <Icon name="users" size={20} />
          </button>
          <span className="chat-close-side">{close}</span>
        </header>
        <label className="chat-search">
          <Icon name="search" size={18} />
          <input type="search" placeholder={showContacts ? 'Search contacts' : 'Search chats'} aria-label="Search people" value={query} onChange={e => setQuery(e.target.value)} />
        </label>
        {perm === 'default' && (
          <p className="chat-notify">
            <Icon name="bell" size={18} /><span>Get notified of new messages</span>
            <button type="button" onClick={() => Notification.requestPermission().then(setPerm)}>Turn on</button>
          </p>
        )}
        <div className="chat-list">
          {!inbox ? <p className="chat-none">Loading…</p> : (
            <>
              {!showContacts && chats.length > 0 && (
                <ul>
                  {chats.map(({ person: p, last, unread }) => (
                    <li key={p.id}>
                      <button type="button" className={unread ? 'unread' : undefined} aria-current={p.id === other ? 'true' : undefined} onClick={() => openChat(p.id)}>
                        <Avatar user={face(p)} size={34} />
                        <span className="grow"><strong>{p.display_name}</strong><small>{last.sender_id === me ? 'You: ' : ''}{preview(last)}</small></span>
                        <span className="meta"><When iso={last.created_at} />{unread > 0 && <b className="badge">{unread}</b>}</span>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
              {showContacts && contacts.length > 0 && (
                <ul>
                  {contacts.map(p => (
                    <li key={p.id}>
                      <button type="button" aria-current={p.id === other ? 'true' : undefined} onClick={() => openChat(p.id)}>
                        <Avatar user={face(p)} size={32} />
                        <span className="grow"><strong>{p.display_name}</strong></span>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
              {!(showContacts ? contacts : chats).length && (
                <p className="chat-none">{query ? 'Nobody by that name.'
                  : showContacts ? 'No contacts yet. Open a chat and tap Add contact.'
                  : 'No chats yet. Message a host or tester from a table.'}</p>
              )}
            </>
          )}
        </div>
      </aside>

      <div className="chat-main">
        <header className="chat-head">
          {other && <button type="button" className="info-btn chat-back" aria-label="All chats" onClick={() => set({ with: null })}><Icon name="back" size={20} /></button>}
          {t && <><Avatar user={face(t.person)} size={32} /><strong>{t.person.display_name}</strong></>}
          {!t && <strong />}
          {t && (
            <button type="button" className={`chat-contact${t.isContact ? ' on' : ''}`} onClick={toggleContact} aria-pressed={t.isContact}>
              <Icon name={t.isContact ? 'userCheck' : 'userAdd'} size={18} />{t.isContact ? 'Contact' : 'Add contact'}
            </button>
          )}
          {close}
        </header>
        {t && t.tables.length > 0 && (
          <ul className="chat-tables" aria-label="Tables you share">
            {t.tables.map(x => (
              <li key={x.id}>
                <Link href={`/tables/${x.slug}`} onClick={() => set({ open: false })}>
                  {x.app.icon_url ? <img src={x.app.icon_url} alt="" width={36} height={36} referrerPolicy="no-referrer" /> : <span className="chat-table-letter">{x.app.name[0]}</span>}
                  <span className="grow">
                    <strong>{x.app.name}</strong>
                    <small>{x.mine ? `You host · ${t.person.display_name} tests` : `${t.person.display_name} hosts · you test`}</small>
                  </span>
                  <TableStatus s={x.status} streak={x.streak} />
                </Link>
              </li>
            ))}
          </ul>
        )}
        {error && <p className="chat-error" role="alert">{error}</p>}
        {!other ? (
          <div className="chat-empty"><Icon name="chat" size={36} /><p>Pick a chat or a contact.</p></div>
        ) : !t ? <p className="chat-none">Loading…</p> : (
          <>
            <div className="chat-scroll">
              <ol className="chat-msgs">
                {t.messages.length === 0 && <li className="chat-start">Say hi to {t.person.display_name}.</li>}
                {t.messages.map((m, i) => {
                  const prev = t.messages[i - 1]
                  const gap = !prev || Date.parse(m.created_at) - Date.parse(prev.created_at) > 30 * 60_000
                  return (
                    <li key={m.id} className={m.sender_id === me ? 'mine' : undefined}>
                      {gap && <span className="chat-time"><When iso={m.created_at} full /></span>}
                      {m.media_path && <Media path={m.media_path} kind={m.media_type} onOpen={setViewing} />}
                      {m.body && <p>{m.body}</p>}
                    </li>
                  )
                })}
                {t.messages.at(-1)?.sender_id === me && t.messages.at(-1)?.read_at && <li className="chat-seen">Seen</li>}
              </ol>
            </div>
            {t.canWrite
              ? <Composer key={t.person.id} name={t.person.display_name} send={send} />
              : <p className="chat-none">You can message people you share a table with, or who wrote to you.</p>}
            {viewing && (
              <Viewer at={viewing} onMove={setViewing} onClose={() => setViewing(null)}
                paths={t.messages.flatMap(m => m.media_type === 'image' && m.media_path ? [m.media_path] : [])} />
            )}
          </>
        )}
      </div>
    </section>
  )
}

/** Where the tester is on this table, as a coloured pill; testing shows the day and a 14-day bar. */
function TableStatus({ s, streak }: { s: string; streak: string | null }) {
  if (s === 'installed') {
    const day = Math.min(Math.floor((Date.now() - Date.parse(streak ?? '')) / 86_400_000) || 0, 13) + 1
    return <span className="chat-status testing"><b>Day {day}/14</b><i style={{ '--p': day / 14 } as React.CSSProperties} /></span>
  }
  const [cls, label] = ({ joined: ['access', 'Getting access'], verified: ['verified', 'Verified'], rejected: ['removed', 'Removed'] } as Record<string, [string, string]>)[s] ?? ['access', s]
  return <span className={`chat-status ${cls}`}><b>{label}</b></span>
}
const MAX = 2000

/** A photo opens in the viewer; a video plays in place. */
function Media({ path, kind, onOpen }: { path: string; kind: Message['media_type']; onOpen: (path: string) => void }) {
  const url = signed.get(path)
  if (!url) return <span className="chat-media missing">{kind === 'video' ? 'Video' : 'Photo'} unavailable</span>
  return kind === 'video'
    ? <video className="chat-media" src={url} controls preload="metadata" playsInline />
    : <button type="button" className="chat-media" aria-label="View photo" onClick={() => onOpen(path)}><img src={url} alt="Photo" loading="lazy" /></button>
}

/** Full-size photo over everything: arrows (or ← →) step through the chat's photos; Esc, ✕ or a click outside closes. */
function Viewer({ paths, at, onMove, onClose }: { paths: string[]; at: string; onMove: (p: string) => void; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null)
  useEffect(() => { ref.current?.showModal() }, [])
  const i = paths.indexOf(at)
  const step = (d: number) => { const p = paths[i + d]; if (p) onMove(p) }
  return (
    <dialog ref={ref} className="viewer" aria-label="Photo" onClose={onClose}
      onClick={e => { if (e.target === e.currentTarget) ref.current?.close() }}
      onKeyDown={e => { if (e.key === 'ArrowLeft') step(-1); if (e.key === 'ArrowRight') step(1) }}>
      <img src={signed.get(at)} alt="Photo" />
      <div className="viewer-bar">
        {paths.length > 1 && <span>{i + 1} / {paths.length}</span>}
        <a href={signed.get(at)} target="_blank" rel="noreferrer" className="info-btn" aria-label="Open original" title="Open original"><Icon name="external" size={20} /></a>
        <button type="button" className="info-btn" aria-label="Close" autoFocus onClick={() => ref.current?.close()}><Icon name="close" size={20} /></button>
      </div>
      {i > 0 && <button type="button" className="viewer-nav prev" aria-label="Previous photo" onClick={() => step(-1)}><Icon name="back" size={22} /></button>}
      {i < paths.length - 1 && <button type="button" className="viewer-nav next" aria-label="Next photo" onClick={() => step(1)}><Icon name="back" size={22} /></button>}
    </dialog>
  )
}

/** Enter sends, Shift+Enter adds a line; attach (or paste) up to 10 photos and videos. Text and files clear once sent. */
function Composer({ name, send }: { name: string; send: (body: string, files: File[]) => Promise<File[] | null> }) {
  const [text, setText] = useState('')
  const [files, setFiles] = useState<File[]>([])
  const [busy, setBusy] = useState(false)
  const picker = useRef<HTMLInputElement>(null)
  const body = text.trim()
  const add = (list: File[]) => setFiles(f => [...f, ...list.filter(x => /^(image|video)\//.test(x.type))].slice(0, MAX_FILES))
  // Object URLs for the previews, revoked when the list changes.
  const [thumbs, setThumbs] = useState<string[]>([])
  useEffect(() => {
    const urls = files.map(f => URL.createObjectURL(f)); setThumbs(urls)
    return () => urls.forEach(u => URL.revokeObjectURL(u))
  }, [files])
  const submit = async () => {
    if ((!body && !files.length) || busy) return
    setBusy(true)
    const left = await send(body, files)
    if (left) setFiles(left) // partly sent: keep what's left, and the text
    else { setText(''); setFiles([]) }
    setBusy(false)
  }
  return (
    <form className="chat-compose" onSubmit={e => { e.preventDefault(); submit() }}>
      {files.length > 0 && (
        <ul className="chat-attach" aria-label="Attachments">
          {files.map((f, i) => (
            <li key={thumbs[i] ?? i}>
              {thumbs[i] && (f.type.startsWith('video/') ? <video src={thumbs[i]} muted /> : <img src={thumbs[i]} alt={f.name} />)}
              <button type="button" aria-label={`Remove ${f.name}`} disabled={busy} onClick={() => setFiles(l => l.filter(x => x !== f))}><Icon name="close" size={14} /></button>
            </li>
          ))}
          <li className="chat-attach-note">{busy ? 'Sending…' : files.length === MAX_FILES ? `Up to ${MAX_FILES}` : `${files.length} of ${MAX_FILES}`}</li>
        </ul>
      )}
      <div className="chat-box">
        <input ref={picker} type="file" accept="image/*,video/*" multiple hidden onChange={e => { add([...(e.target.files ?? [])]); e.target.value = '' }} />
        <button type="button" className="chat-attach-btn" aria-label="Attach photos or videos" title="Photos or videos" disabled={busy || files.length >= MAX_FILES} onClick={() => picker.current?.click()}>
          <Icon name="image" size={20} />
        </button>
        <textarea
          onPaste={e => { const list = [...e.clipboardData.files]; if (list.some(x => /^(image|video)\//.test(x.type))) { e.preventDefault(); add(list) } }}
          name="body" maxLength={MAX} rows={1} placeholder={`Message ${name}`} aria-label={`Message ${name}`} autoFocus
          value={text} onChange={e => setText(e.target.value)}
          onKeyDown={e => { if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) { e.preventDefault(); submit() } }}
        />
        {text.length > MAX - 200 && <small className="chat-count">{MAX - text.length}</small>}
        <button type="submit" className="chat-send" aria-label="Send" disabled={(!body && !files.length) || busy}><Icon name="send" size={18} /></button>
      </div>
    </form>
  )
}

/** Time in the viewer's own timezone. */
function When({ iso, full }: { iso: string; full?: boolean }) {
  const d = new Date(iso)
  const today = d.toDateString() === new Date().toDateString()
  const text = today ? d.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })
    : full ? d.toLocaleString([], { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' })
    : d.toLocaleDateString([], { month: 'short', day: 'numeric' })
  return <time dateTime={iso}>{text}</time>
}
