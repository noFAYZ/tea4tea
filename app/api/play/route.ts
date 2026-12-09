import { randomUUID } from 'node:crypto'
import { cookies } from 'next/headers'
import { NextResponse, type NextRequest } from 'next/server'
import { getUser } from '@/utils/supabase/server'
import { PLAY_SCOPES, saveConnection } from '@/utils/play'

// Connect Google Play: plain Google OAuth code flow (separate from Supabase login, so any Google account
// that owns a Play Console works). Offline access → refresh token stored encrypted → no repeat sign-ins.
// GET /api/play?next=/somewhere starts it; Google calls back here with ?code&state.
export async function GET(req: NextRequest) {
  const url = new URL(req.url)
  const redirectUri = `${url.origin}/api/play`
  const user = await getUser()
  if (!user) return NextResponse.redirect(`${url.origin}/login`)

  const jar = await cookies()
  const secure = process.env.NODE_ENV === 'production'
  const code = url.searchParams.get('code')
  const [state, next = '/settings'] = (jar.get('play_state')?.value ?? '').split('|')
  const fail = (msg: string) => {
    const dest = new URL(next, url.origin) // next may carry its own query (e.g. /profile?import=1)
    dest.searchParams.set('error', msg)
    return NextResponse.redirect(dest)
  }

  if (!code) {
    if (url.searchParams.get('error')) return fail('Google Play access was not granted.')
    const wanted = url.searchParams.get('next') ?? '/settings'
    const safeNext = wanted.startsWith('/') && !wanted.startsWith('//') ? wanted : '/settings' // no open redirect
    const newState = randomUUID()
    jar.set('play_state', `${newState}|${safeNext}`, { httpOnly: true, secure, sameSite: 'lax', path: '/api/play', maxAge: 600 })
    const auth = new URL('https://accounts.google.com/o/oauth2/v2/auth')
    auth.search = new URLSearchParams({
      client_id: process.env.GOOGLE_CLIENT_ID!,
      redirect_uri: redirectUri,
      response_type: 'code',
      scope: PLAY_SCOPES,
      state: newState,
      access_type: 'offline',
      prompt: 'select_account consent', // consent guarantees Google returns a refresh token
    }).toString()
    return NextResponse.redirect(auth)
  }

  if (!state || url.searchParams.get('state') !== state) return fail('Google sign-in expired. Please try again.')
  jar.delete({ name: 'play_state', path: '/api/play' })

  const res = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    body: new URLSearchParams({
      code,
      client_id: process.env.GOOGLE_CLIENT_ID!,
      client_secret: process.env.GOOGLE_CLIENT_SECRET!,
      redirect_uri: redirectUri,
      grant_type: 'authorization_code',
    }),
  })
  if (!res.ok) return fail('Could not connect to Google Play. Please try again.')
  const { refresh_token, id_token } = await res.json()
  if (!refresh_token) return fail('Google didn’t return offline access. Disconnect tea4tea in your Google account settings and try again.')

  // id_token came straight from Google's token endpoint over TLS, so reading its payload without verifying is fine.
  const email = JSON.parse(Buffer.from(String(id_token).split('.')[1] ?? '', 'base64url').toString() || '{}').email ?? 'Google account'
  await saveConnection(user.id, email, refresh_token)
  return NextResponse.redirect(`${url.origin}${next}`)
}
