'use client'
import { useCallback, useEffect, useState, useSyncExternalStore } from 'react'
import Link from 'next/link'
import { Avatar } from '@/app/brand'
import { Icon } from '@/app/icons'
import { browserClient } from '@/utils/supabase/client'

// Floating chat dock (bottom right; full screen on phones). Talks to Supabase from the browser with the user's own
// session, so the RLS in supabase/011_messages.sql decides who can read and write; new messages arrive over Realtime.

type Person = { id: string; display_name: string; avatar_url: string }
type Message = { id: number; sender_id: string; recipient_id: string; body: string; created_at: string; read_at: string | null }
type Inbox = { conversations: { person: Person; last: Message; unread: number }[]; contacts: Person[] }
type Shared = { id: string; app: { name: string; icon_url: string | null }; mine: boolean; status: string; streak: string | null }
type Thread = { person: Person; messages: Message[]; isContact: boolean; canWrite: boolean; tables: Shared[] }

// ── Tiny store shared by the dock, the nav button and every Message button ──
let state = { open: false, with: null as string | null, unread: 0 }
const listeners = new Set<() => void>()
const set = (p: Partial<typeof state>) => { state = { ...state, ...p }; listeners.forEach(f => f()) }
const useChat = () => useSyncExternalStore(f => { listeners.add(f); return () => listeners.delete(f) }, () => state, () => state)
const openChat = (id: string | null = null) => set({ open: true, with: id })

export function ChatButton({ to, name, compact }: { to: string; name: string; compact?: boolean }) {
  return compact
    ? <button type="button" className="info-btn" aria-label={`Message ${name}`} title="Message" onClick={() => openChat(to)}><Icon name="chat" size={20} /></button>
    : <md-outlined-button type="button" has-icon onClick={() => openChat(to)}><Icon slot="icon" name="chat" size={18} />Message</md-outlined-button>
}

/** Floating Messages button; shows the unread count. */
export function ChatFab() {
  const { open, unread } = useChat()
  if (open) return null
  return (
    <button type="button" className="fab chat-fab" aria-controls="chat" aria-expanded={false} onClick={() => set({ open: true, with: null })}>
      <Icon name="chat" size={22} />
      <span>Messages</span>
      {unread > 0 && <b className="badge" aria-label={`${unread} unread`}>{unread > 99 ? '99+' : unread}</b>}
    </button>
  )
}

const sb = () => browserClient()
const face = (p: Person) => ({ name: p.display_name || '?', picture: p.avatar_url })
const unknown = (id: string): Person => ({ id, display_name: 'Someone', avatar_url: '' })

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
const SHARED = 'status, streak_start, table:tables!inner(id, owner_id, app:apps(name, icon_url))'
type SharedRow = { status: string; streak_start: string | null; table: { id: string; owner_id: string; app: Shared['app'] } }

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
  if (messages.some(m => m.recipient_id === me && !m.read_at)) {
    await sb().from('messages').update({ read_at: new Date().toISOString() }).eq('sender_id', other).eq('recipient_id', me).is('read_at', null)
    await countUnread(me)
  }
  const shared = (rows: unknown, mine: boolean) => ((rows ?? []) as SharedRow[]).map(r => ({ id: r.table.id, app: r.table.app, mine, status: r.status, streak: r.streak_start }))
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

  useEffect(() => set({ unread }), [unread])

  // New messages to me: reload the open view and the badge.
  // The session token must be on the socket before joining, or RLS treats us as anonymous and sends nothing.
  useEffect(() => {
    let ch: ReturnType<ReturnType<typeof sb>['channel']> | undefined, dead = false
    sb().auth.getSession().then(async ({ data }: { data: { session: { access_token: string } | null } }) => {
      if (dead || !data.session) return
      await sb().realtime.setAuth(data.session.access_token)
      ch = sb().channel(`chat:${me}`)
        .on('postgres_changes', { event: 'INSERT', schema: 'public', table: 'messages', filter: `recipient_id=eq.${me}` }, () => {
          setVersion(v => v + 1)
          if (!state.open) countUnread(me)
        })
        .subscribe()
    })
    return () => { dead = true; if (ch) sb().removeChannel(ch) }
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
    const esc = (e: KeyboardEvent) => { if (e.key === 'Escape') set({ open: false }) }
    document.addEventListener('keydown', esc)
    return () => document.removeEventListener('keydown', esc)
  }, [open])

  /** True when sent; on failure the composer keeps the text. */
  const send = useCallback(async (body: string) => {
    if (!other) return false
    setError('')
    const { data, error } = await sb().from('messages').insert({ recipient_id: other, body }).select().single()
    if (error) { setError(error.code === '42501' ? 'You can only message people you share a table with.' : error.message ?? 'Couldn’t send. Try again.'); return false }
    setThread(t => t && { ...t, messages: [...t.messages, data as Message] })
    loadInbox(me).then(setInbox).catch(() => {}) // move this chat to the top
    return true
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
        <div className="chat-list">
          {!inbox ? <p className="chat-none">Loading…</p> : (
            <>
              {!showContacts && chats.length > 0 && (
                <ul>
                  {chats.map(({ person: p, last, unread }) => (
                    <li key={p.id}>
                      <button type="button" className={unread ? 'unread' : undefined} aria-current={p.id === other ? 'true' : undefined} onClick={() => openChat(p.id)}>
                        <Avatar user={face(p)} size={34} />
                        <span className="grow"><strong>{p.display_name}</strong><small>{last.sender_id === me ? 'You: ' : ''}{last.body}</small></span>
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
                <Link href={`/tables/${x.id}`} onClick={() => set({ open: false })}>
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
                      <p>{m.body}</p>
                    </li>
                  )
                })}
              </ol>
            </div>
            {t.canWrite
              ? <Composer key={t.person.id} name={t.person.display_name} send={send} />
              : <p className="chat-none">You can message people you share a table with, or who wrote to you.</p>}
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

/** Enter sends, Shift+Enter adds a line. The text clears only once the message is saved. */
function Composer({ name, send }: { name: string; send: (body: string) => Promise<boolean> }) {
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const body = text.trim()
  const submit = async () => {
    if (!body || busy) return
    setBusy(true)
    if (await send(body)) setText('')
    setBusy(false)
  }
  return (
    <form className="chat-compose" onSubmit={e => { e.preventDefault(); submit() }}>
      <div className="chat-box">
        <textarea
          name="body" maxLength={MAX} rows={1} placeholder={`Message ${name}`} aria-label={`Message ${name}`} autoFocus
          value={text} onChange={e => setText(e.target.value)}
          onKeyDown={e => { if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) { e.preventDefault(); submit() } }}
        />
        {text.length > MAX - 200 && <small className="chat-count">{MAX - text.length}</small>}
        <button type="submit" className="chat-send" aria-label="Send" disabled={!body || busy}><Icon name="send" size={18} /></button>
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
