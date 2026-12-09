import { NextResponse } from 'next/server'
import { deviceToken, deviceUser, hashToken } from '@/utils/devices'
import { createAdminClient } from '@/utils/supabase/admin'

// The phone app's daily check-in. Auth: `Authorization: Bearer <device token>` (from /api/device/pair).
// GET  → { packages } to look for (apps of tables the user is testing).
// POST { installed: string[] } → { tables } after updating the 14-day runs (rules: check_in in supabase/005_verification.sql).
// DELETE → unlink.
// Privacy: the phone only ever reports packages from the GET list, never the rest of its apps.
// ponytail: trusts the app's report; add Play Integrity attestation before credits are worth real money.

const unauthorized = () => NextResponse.json({ error: 'This phone isn’t linked. Link it again from tea4tea.' }, { status: 401 })

export async function GET(req: Request) {
  const user = await deviceUser(req)
  if (!user) return unauthorized()
  const { data, error } = await createAdminClient().from('table_members')
    .select('table:tables(app:apps(package_name))').eq('user_id', user).in('status', ['joined', 'installed'])
  if (error) return NextResponse.json({ error: error.message }, { status: 500 })
  const packages = [...new Set((data as unknown as { table: { app: { package_name: string } } }[]).map(m => m.table.app.package_name))]
  return NextResponse.json({ packages })
}

// DELETE → the app's "Unlink this phone": forget this device so Settings stops listing it.
export async function DELETE(req: Request) {
  const token = deviceToken(req)
  if (token) await createAdminClient().from('devices').delete().eq('token_hash', hashToken(token))
  return NextResponse.json({ ok: true })
}

const PKG =/^[a-zA-Z][\w]*(\.[a-zA-Z][\w]*)+$/

export async function POST(req: Request) {
  const user = await deviceUser(req)
  if (!user) return unauthorized()
  const { installed } = await req.json().catch(() => ({}))
  if (!Array.isArray(installed) || installed.length > 500 || !installed.every(p => typeof p === 'string' && PKG.test(p))) {
    return NextResponse.json({ error: 'installed must be a list of package names' }, { status: 400 })
  }
  const { data, error } = await createAdminClient().rpc('check_in', { p_user: user, p_installed: installed })
  if (error) return NextResponse.json({ error: error.message }, { status: 500 })
  return NextResponse.json({ tables: data })
}
