import { NextResponse } from 'next/server'
import { connectFromSignIn, deleteConnection, getConnection, importPlayApps, listImportable } from '@/utils/play'
import { bearerUser } from '@/utils/supabase/bearer'

// Google Play for the Android app (auth: `Authorization: Bearer <Supabase access token>`).
// Connecting (Google's consent screen) happens once on the web: /api/play?next=/settings.
// GET            → { connected, email, since }
// GET ?list=1    → … + { apps: [{ packageName, name, iconUrl, state: new|mine|taken }] }
// POST { packages } → import / refresh those apps
// PUT { code } | { access_token, refresh_token } → keep the app's Google consent as the connection (see connectFromSignIn)
// DELETE         → disconnect

const json = NextResponse.json
const signIn = () => json({ error: 'Please sign in again.' }, { status: 401 })

export async function GET(req: Request) {
  const user = await bearerUser(req)
  if (!user) return signIn()
  const conn = await getConnection(user.id)
  if (!conn) return json({ connected: false })
  const base = { connected: true, email: conn.google_email, since: conn.created_at }
  if (!new URL(req.url).searchParams.get('list')) return json(base)
  try {
    const list = await listImportable(user.id)
    return list ? json({ ...base, apps: list.apps }) : json({ connected: false }) // access revoked at Google
  } catch (e) {
    return json({ ...base, error: (e as Error).message }, { status: 502 })
  }
}

export async function POST(req: Request) {
  const user = await bearerUser(req)
  if (!user) return signIn()
  const { packages } = await req.json().catch(() => ({}))
  if (!Array.isArray(packages) || !packages.every(p => typeof p === 'string')) return json({ error: 'packages must be a list' }, { status: 400 })
  const error = await importPlayApps(user.id, packages)
  return error ? json({ error }, { status: 400 }) : json({ ok: true })
}

export async function PUT(req: Request) {
  const user = await bearerUser(req)
  if (!user) return signIn()
  const body = await req.json().catch(() => ({}))
  if (body.code) {
    // Android's Play consent returns a one-time server auth code (no redirect URI) → swap it for tokens.
    const res = await fetch('https://oauth2.googleapis.com/token', {
      method: 'POST',
      body: new URLSearchParams({
        code: String(body.code), client_id: process.env.GOOGLE_CLIENT_ID!, client_secret: process.env.GOOGLE_CLIENT_SECRET!,
        grant_type: 'authorization_code', redirect_uri: '',
      }),
    })
    const t = res.ok ? await res.json() : {}
    await connectFromSignIn(user.id, t.access_token, t.refresh_token, user.email ?? undefined)
  } else {
    await connectFromSignIn(user.id, body.access_token, body.refresh_token)
  }
  const conn = await getConnection(user.id)
  return json(conn ? { connected: true, email: conn.google_email, since: conn.created_at } : { connected: false })
}

export async function DELETE(req: Request) {
  const user = await bearerUser(req)
  if (!user) return signIn()
  await deleteConnection(user.id)
  return json({ ok: true })
}
