import { cache } from 'react'
import { createClient, getUser } from '@/utils/supabase/server'

// Reads go through the user's own client, so RLS (supabase/schema.sql) decides what they can see.

export type TesterStatus = 'joined' | 'installed' | 'feedback' | 'pending' | 'verified' | 'rejected'
export type AppInfo = { name: string; package_name: string; icon_url?: string | null; category?: string | null; description?: string | null }
export type MyApp = AppInfo & { id: string; tables: number; short_description: string | null }
export type Member = { user_id: string; status: TesterStatus; streak_start: string | null; last_seen: string | null; group_at: string | null; optin_at: string | null; profile: { display_name: string; avatar_url: string } }
export type Table = {
  id: string
  slug: string // app-named URL key, /tables/lumen-notes (supabase/016_slugs.sql)
  seats: number
  filled: number
  notes: string | null
  group_email: string | null // Google Group testers join to get access (supabase/008_groups.sql)
  created_at: string
  owner_id: string
  app: AppInfo
  owner: { display_name: string; avatar_url: string | null }
  mine: boolean
  myStatus?: TesterStatus
  myStreak?: string | null // start of my current 14-day run
  hostTests?: number // how many apps the host is testing for others (supabase/014_credits.sql host_giving)
}

const TABLE_COLS = 'id, slug, seats, filled, notes, group_email, created_at, owner_id, app:apps(name, package_name, icon_url, category, description), owner:profiles!tables_owner_id_fkey(display_name, avatar_url)'
// Card lists: the same minus the app description (up to 4,000 characters each, never shown on a card).
const LIST_COLS = TABLE_COLS.replace(', description)', ')')
// (!fkey hint: tables reaches profiles both via owner_id and via table_members, so PostgREST needs to be told which)

export const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

// Supabase errors are plain objects; rethrow as Error so Next shows a real message and stack.
function fail(e: { code?: string; message: string }): never {
  throw new Error(e.code === 'PGRST205'
    ? `Database not set up: run supabase/schema.sql in the Supabase SQL Editor (${e.message})`
    : e.message)
}

async function session() {
  const user = await getUser()
  if (!user) throw new Error('Not signed in')
  return { user, sb: await createClient() }
}

/** [pending]: tests in progress (installed), each +1 credit once it reaches day 14. */
export const getProfile = cache(async () => {
  const { user, sb } = await session()
  const [{ data, error }, { count }] = await Promise.all([
    sb.from('profiles').select('display_name, credits, onboarded_at').eq('id', user.id).single(),
    sb.from('table_members').select('table_id', { count: 'exact', head: true }).eq('user_id', user.id).eq('status', 'installed'),
  ])
  if (error) fail(error)
  return { ...(data as { display_name: string; credits: number; onboarded_at: string | null }), pending: count ?? 0 }
})

// ponytail: newest 100 tables by others + all my memberships; add pagination when the list outgrows that.
/** Home's tables: everyone else's (mine are under My apps → Hosting), with my status where I joined. */
export async function getTables(): Promise<Table[]> {
  const { user, sb } = await session()
  const [tables, members, giving] = await Promise.all([
    sb.from('tables').select(LIST_COLS).order('created_at', { ascending: false }).limit(100),
    sb.from('table_members').select('table_id, status, streak_start').eq('user_id', user.id),
    sb.rpc('host_giving'),
  ])
  if (tables.error) fail(tables.error)
  const my = new Map((members.data ?? []).map(m => [m.table_id as string, m]))
  const gives = new Map(((giving.data ?? []) as { user_id: string; tests: number }[]).map(g => [g.user_id, g.tests]))
  return (tables.data as unknown as Table[]).map(t => ({
    ...t, mine: t.owner_id === user.id, hostTests: gives.get(t.owner_id) ?? 0,
    myStatus: my.get(t.id)?.status as TesterStatus | undefined, myStreak: my.get(t.id)?.streak_start as string | null | undefined,
  }))
}

/** [key]: the table's slug, or its id (old links; the page redirects those to the slug). */
export async function getTable(key: string) {
  const { user, sb } = await session()
  const { data, error } = await sb.from('tables')
    .select(`${TABLE_COLS}, mine:table_members(status, streak_start, last_seen, group_at, optin_at)`)
    .eq(UUID.test(key) ? 'id' : 'slug', key).eq('mine.user_id', user.id).maybeSingle()
  if (error) fail(error)
  if (!data) return null
  const { mine: rows, ...t } = data as unknown as Table & { mine: { status: string; streak_start: string | null; last_seen: string | null; group_at: string | null; optin_at: string | null }[] }
  const me = { data: rows[0] }
  const id = t.id
  const mine = t.owner_id === user.id
  // Host-only extras: a second round trip, but only on your own table.
  const [members, emails] = await Promise.all([
    mine ? sb.from('table_members').select('user_id, status, streak_start, last_seen, group_at, optin_at, profile:profiles(display_name, avatar_url)').eq('table_id', id).order('joined_at') : null,
    mine ? sb.rpc('tester_emails', { p_table: id }) : null,
  ])
  return {
    ...t,
    mine,
    myStatus: me.data?.status as TesterStatus | undefined,
    myStreak: me.data?.streak_start as string | null | undefined,
    myLastSeen: me.data?.last_seen as string | null | undefined,
    myGroup: !!me.data?.group_at,
    myOptin: !!me.data?.optin_at,
    members: (members?.data ?? []) as unknown as Member[],
    emails: (emails?.data ?? []) as string[],
  }
}

export async function getMyApps(): Promise<MyApp[]> {
  const { user, sb } = await session()
  const { data, error } = await sb.from('apps')
    .select('id, name, package_name, icon_url, short_description, category, tables(count)').eq('owner_id', user.id).order('created_at')
  if (error) fail(error)
  return data.map(({ tables, ...a }) => ({ ...a, tables: tables[0]?.count ?? 0 }))
}

/** Every table I've joined (with my status) and every table I host, newest first. */
export async function getMyTables() {
  const { user, sb } = await session()
  const [joined, hosting] = await Promise.all([
    sb.from('table_members').select(`status, streak_start, table:tables(${LIST_COLS})`).eq('user_id', user.id).order('joined_at', { ascending: false }),
    sb.from('tables').select(LIST_COLS).eq('owner_id', user.id).order('created_at', { ascending: false }),
  ])
  if (joined.error) fail(joined.error)
  if (hosting.error) fail(hosting.error)
  return {
    joined: (joined.data as unknown as { status: TesterStatus; streak_start: string | null; table: Table }[])
      .map(m => ({ ...m.table, mine: false, myStatus: m.status, myStreak: m.streak_start })),
    hosting: (hosting.data as unknown as Table[]).map(t => ({ ...t, mine: true })),
  }
}

/** tea4tea's own Play package: new users start by testing it (welcome page). */
export const TEA4TEA_PACKAGE = 'xyz.fayzan.tea4tea'

/** The newest tea4tea table with a free seat that isn't mine, or null. */
export async function getTea4teaTable() {
  const { user, sb } = await session()
  const { data } = await sb.from('tables').select('id, seats, filled, owner_id, app:apps!inner(name, package_name, icon_url, category)')
    .eq('app.package_name', TEA4TEA_PACKAGE).order('created_at', { ascending: false }).limit(5)
  type Row = { id: string; seats: number; filled: number; owner_id: string; app: AppInfo }
  return ((data ?? []) as unknown as Row[]).find(t => t.owner_id !== user.id && t.filled < t.seats) ?? null
}

/** Join page of a Google Group, from its email (name@googlegroups.com, or name@domain for Workspace groups). */
export const groupUrl = (email: string) => {
  const [name, domain] = email.split('@')
  return domain === 'googlegroups.com' ? `https://groups.google.com/g/${name}` : `https://groups.google.com/a/${domain}/g/${name}`
}
export const testingUrl = (pkg: string) => `https://play.google.com/apps/testing/${encodeURIComponent(pkg)}`
export const listingUrl = (pkg: string) => `https://play.google.com/store/apps/details?id=${encodeURIComponent(pkg)}`

/** My linked phones (tea4tea Android app). Unused pairing codes are left out. */
export const getDevices = cache(async () => {
  const { user, sb } = await session()
  const { data } = await sb.from('devices').select('id, name, last_seen, created_at').eq('user_id', user.id).not('token_hash', 'is', null).order('created_at')
  return (data ?? []) as { id: string; name: string | null; last_seen: string | null; created_at: string }[]
})

export const getPlayEmail = cache(async () => {
  const { user, sb } = await session()
  const { data } = await sb.from('profiles').select('play_email').eq('id', user.id).single()
  return (data?.play_email as string | null) || user.email
})// ── Chat (the dock in app/(app)/chat.tsx loads the rest in the browser) ──

export const getUnreadCount = cache(async () => {
  const { user, sb } = await session()
  const { count } = await sb.from('messages').select('id', { count: 'exact', head: true }).eq('recipient_id', user.id).is('read_at', null)
  return count ?? 0
})