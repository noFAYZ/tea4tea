import { isCategory } from './categories'
import { seal, unseal } from './seal'
import { createAdminClient } from './supabase/admin'

// Two Google APIs, one connection:
// - Play Developer Reporting API: apps:search lists every app the account can see (Publisher API can't list).
// - Android Publisher API: store listing title, short description and icon per app.
export const PLAY_SCOPES = [
  'openid',
  'email',
  'https://www.googleapis.com/auth/playdeveloperreporting',
  'https://www.googleapis.com/auth/androidpublisher',
].join(' ')

export const PLAY_APIS = ['Google Play Developer Reporting API', 'Google Play Android Developer API']

// Google sign-in (Supabase, same OAuth client) asks for these too, so one consent both signs in and connects Play.
export const SIGNIN_PLAY_SCOPES = PLAY_SCOPES.split(' ').filter(s => s.startsWith('https://')).join(' ')

/**
 * After a Google sign-in, keep its offline token as the Play connection: only if Google returned one, the user left
 * Play access ticked on the consent screen, the token is for our client, and no connection exists yet (an account
 * connected separately on purpose is never replaced). Never throws: sign-in must not fail over this.
 */
export async function connectFromSignIn(userId: string, accessToken?: string | null, refreshToken?: string | null, fallbackEmail?: string) {
  try {
    if (!accessToken || !refreshToken || await getConnection(userId)) return
    const res = await fetch(`https://oauth2.googleapis.com/tokeninfo?access_token=${encodeURIComponent(accessToken)}`, { cache: 'no-store' })
    if (!res.ok) return
    const info = await res.json()
    const granted = String(info.scope ?? '').split(' ')
    if (info.aud !== process.env.GOOGLE_CLIENT_ID || !SIGNIN_PLAY_SCOPES.split(' ').every(s => granted.includes(s))) return
    // Android's Play-only consent has no email scope: the account picked is the one signed in with.
    await saveConnection(userId, info.email ?? fallbackEmail ?? 'Google account', refreshToken)
  } catch {}
}

// ── Stored connection (refresh token, encrypted; table is server-only) ──────
export async function saveConnection(userId: string, googleEmail: string, refreshToken: string) {
  const { error } = await createAdminClient().from('play_connections')
    .upsert({ user_id: userId, google_email: googleEmail, refresh_token: seal(refreshToken), created_at: new Date().toISOString() })
  if (error) throw new Error(error.message)
}

export async function getConnection(userId: string) {
  const { data } = await createAdminClient().from('play_connections')
    .select('google_email, created_at, refresh_token').eq('user_id', userId).maybeSingle()
  return data as { google_email: string; created_at: string; refresh_token: string } | null
}

export async function deleteConnection(userId: string) {
  const conn = await getConnection(userId)
  if (!conn) return
  // Best effort revoke at Google; the row goes regardless.
  await fetch('https://oauth2.googleapis.com/revoke', { method: 'POST', body: new URLSearchParams({ token: unseal(conn.refresh_token) }) }).catch(() => {})
  await createAdminClient().from('play_connections').delete().eq('user_id', userId)
}

/** Fresh access token from the stored refresh token, or null if not connected / access was revoked. */
// ponytail: refreshes on every call (one extra request per import step); cache it if imports get chatty.
export async function getAccessToken(userId: string) {
  const conn = await getConnection(userId)
  if (!conn) return null
  const res = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    body: new URLSearchParams({
      client_id: process.env.GOOGLE_CLIENT_ID!,
      client_secret: process.env.GOOGLE_CLIENT_SECRET!,
      refresh_token: unseal(conn.refresh_token),
      grant_type: 'refresh_token',
    }),
    cache: 'no-store',
  })
  if (!res.ok) {
    // invalid_grant = user revoked access or token expired: drop it so the UI asks to reconnect.
    if ((await res.json().catch(() => ({}))).error === 'invalid_grant') await createAdminClient().from('play_connections').delete().eq('user_id', userId)
    return null
  }
  return (await res.json()).access_token as string
}

// ── Google Play data ────────────────────────────────────────────────────────
export type PlayApp = { packageName: string; displayName?: string }

export async function listPlayApps(token: string): Promise<PlayApp[]> {
  const apps: PlayApp[] = []
  let pageToken = ''
  do {
    const url = new URL('https://playdeveloperreporting.googleapis.com/v1beta1/apps:search')
    if (pageToken) url.searchParams.set('pageToken', pageToken)
    const res = await fetch(url, { headers: { Authorization: `Bearer ${token}` }, cache: 'no-store' })
    const body = await res.json()
    if (!res.ok) throw new Error(`Google Play: ${body.error?.message ?? res.statusText}`)
    apps.push(...(body.apps ?? []))
    pageToken = body.nextPageToken ?? ''
  } while (pageToken)
  return apps
}

export type AppDetails = { title?: string; shortDescription?: string; description?: string; iconUrl?: string; category?: string }

// The Publisher API has no category field, so read it from the public store page when the app is live.
// Reads the page's JSON-LD "applicationCategory" (the first category *link* is a FAMILY nav item, not the app's).
// ponytail: HTML scrape; unpublished apps (404) just get none and owners pick it in the UI.
async function publicCategory(pkg: string) {
  const res = await fetch(`https://play.google.com/store/apps/details?id=${encodeURIComponent(pkg)}&hl=en`, { cache: 'no-store' }).catch(() => null)
  if (!res?.ok) return undefined
  const id = (await res.text()).match(/"applicationCategory":"([A-Z_]+)"/)?.[1]
  return isCategory(id) ? id : undefined
}

/** Store listing title, short description and icon via a throwaway (deleted) Publisher API edit. */
// Listing and icon are fetched independently, so a missing listing doesn't lose the icon (or vice versa).
// Icon is Google's hosted URL; copy into Supabase Storage if Google ever expires those links.
export async function fetchAppDetails(token: string, pkg: string): Promise<AppDetails> {
  const [listing, category] = await Promise.all([fetchListing(token, pkg), publicCategory(pkg)])
  return { ...listing, category }
}

async function fetchListing(token: string, pkg: string): Promise<AppDetails> {
  const base = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(pkg)}/edits`
  const call = async (path: string, method = 'GET') => {
    const res = await fetch(base + path, { method, headers: { Authorization: `Bearer ${token}` }, cache: 'no-store' })
    if (!res.ok) throw new Error(`${method} ${path || '/'} → ${res.status}`)
    return method === 'DELETE' ? null : res.json()
  }
  let editId: string | undefined
  try {
    editId = (await call('', 'POST')).id as string
    const { defaultLanguage: lang } = await call(`/${editId}/details`)
    const [listing, icon] = await Promise.allSettled([call(`/${editId}/listings/${lang}`), call(`/${editId}/listings/${lang}/icon`)])
    const l = listing.status === 'fulfilled' ? listing.value : {}
    const i = icon.status === 'fulfilled' ? icon.value : {}
    return { title: l.title, shortDescription: l.shortDescription, description: l.fullDescription, iconUrl: i.images?.[0]?.url }
  } catch (e) {
    console.error(`Play details for ${pkg} failed:`, (e as Error).message) // e.g. 403 = no listing permission
    return {}
  } finally {
    if (editId) call(`/${editId}`, 'DELETE').catch(() => {})
  }
}

// ── Shared import flow (web modal + Android app API) ───────────────────────
export type Importable = { packageName: string; name: string; iconUrl?: string; state: 'new' | 'mine' | 'taken' }

/** Apps the connected Play account can see, with store title + icon, and whether they're already on tea4tea. null = not connected. */
// ponytail: one Publisher API edit per app per call; fine for typical accounts, paginate if huge.
export async function listImportable(userId: string): Promise<{ email: string; apps: Importable[] } | null> {
  const token = await getAccessToken(userId)
  if (!token) return null
  const play = await listPlayApps(token) // throws with Google's message (e.g. API not enabled)
  const pkgs = play.map(a => a.packageName)
  const [conn, details, taken] = await Promise.all([
    getConnection(userId),
    Promise.all(pkgs.map(p => fetchAppDetails(token, p))),
    pkgs.length ? createAdminClient().from('apps').select('package_name, owner_id').eq('platform', 'android').in('package_name', pkgs) : null,
  ])
  const owner = new Map((taken?.data ?? []).map(a => [a.package_name as string, a.owner_id as string]))
  return {
    email: conn?.google_email ?? '',
    apps: play.map((a, i) => ({
      packageName: a.packageName,
      name: details[i].title || a.displayName || a.packageName,
      iconUrl: details[i].iconUrl,
      state: !owner.has(a.packageName) ? 'new' : owner.get(a.packageName) === userId ? 'mine' : 'taken',
    })),
  }
}

/** Import (or refresh) the picked packages. Ownership proof: only packages this Play account can see. Returns an error or null. */
export async function importPlayApps(userId: string, packages: string[]): Promise<string | null> {
  const token = await getAccessToken(userId)
  if (!token) return 'Google Play isn’t connected. Connect it in Settings.'
  const picked = new Set(packages)
  const admin = createAdminClient()
  // Never touch apps another account already listed; the upsert below would otherwise reassign them.
  const { data: existing } = await admin.from('apps').select('package_name, owner_id, category').eq('platform', 'android').in('package_name', [...picked])
  for (const e of existing ?? []) if (e.owner_id !== userId) picked.delete(e.package_name)
  const keptCategory = new Map((existing ?? []).map(e => [e.package_name as string, e.category as string | null]))
  const chosen = (await listPlayApps(token)).filter(a => picked.has(a.packageName))
  // ponytail: details fetched in parallel, fine for a handful of apps; batch it if accounts have hundreds.
  const rows = await Promise.all(chosen.map(async a => {
    const d = await fetchAppDetails(token, a.packageName)
    return {
      owner_id: userId,
      platform: 'android',
      package_name: a.packageName,
      name: d.title || a.displayName || a.packageName,
      short_description: d.shortDescription ?? null,
      description: d.description ?? null,
      icon_url: d.iconUrl ?? null,
      category: d.category ?? keptCategory.get(a.packageName) ?? null, // don't wipe a category the owner picked
    }
  }))
  if (!rows.length) return null
  // Upsert (not insert-or-ignore): re-importing an app you own refreshes its title, description and icon.
  const { error } = await admin.from('apps').upsert(rows, { onConflict: 'platform,package_name' })
  return error?.message ?? null
}
