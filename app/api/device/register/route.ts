import { randomBytes } from 'node:crypto'
import { NextResponse } from 'next/server'
import { hashToken } from '@/utils/devices'
import { createAdminClient } from '@/utils/supabase/admin'
import { bearerUser } from '@/utils/supabase/bearer'

// POST { name } with `Authorization: Bearer <Supabase access token>` → { token }.
// The Android app turns on "Verify tests on this phone" for the signed-in user; the device token then
// authenticates its background check-ins (/api/device/checkin) without needing a live login session.
export async function POST(req: Request) {
  const user = await bearerUser(req)
  if (!user) return NextResponse.json({ error: 'Please sign in again.' }, { status: 401 })
  const { name } = await req.json().catch(() => ({}))
  const token = randomBytes(32).toString('base64url')
  const { error } = await createAdminClient().from('devices').insert({
    user_id: user.id,
    name: String(name || 'Android phone').slice(0, 60),
    token_hash: hashToken(token),
    last_seen: new Date().toISOString(),
  })
  if (error) return NextResponse.json({ error: error.message }, { status: 500 })
  return NextResponse.json({ token })
}
