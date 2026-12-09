import { NextResponse } from 'next/server'
import { deleteAccount } from '@/utils/account'
import { bearerUser } from '@/utils/supabase/bearer'

// DELETE with `Authorization: Bearer <Supabase access token>` → deletes the account (Android app).
export async function DELETE(req: Request) {
  const user = await bearerUser(req)
  if (!user) return NextResponse.json({ error: 'Please sign in again.' }, { status: 401 })
  try {
    await deleteAccount(user.id)
    return NextResponse.json({ ok: true })
  } catch (e) {
    return NextResponse.json({ error: (e as Error).message }, { status: 500 })
  }
}
