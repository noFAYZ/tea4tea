import { createHash } from 'node:crypto'
import { createAdminClient } from './supabase/admin'

// Linked phones (tea4tea Android app). Only sha256 of the device token is stored.
export const hashToken = (token: string) => createHash('sha256').update(token).digest('hex')

export const deviceToken = (req: Request) => req.headers.get('authorization')?.match(/^Bearer (\S{20,})$/)?.[1]

/** user_id for a request's `Authorization: Bearer <device token>`, or null. Also stamps last_seen. */
export async function deviceUser(req: Request) {
  const token = deviceToken(req)
  if (!token) return null
  const { data } = await createAdminClient().from('devices')
    .update({ last_seen: new Date().toISOString() }).eq('token_hash', hashToken(token)).select('user_id').maybeSingle()
  return (data?.user_id as string | undefined) ?? null
}
