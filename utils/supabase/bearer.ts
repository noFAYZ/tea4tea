import { createAdminClient } from './admin'

/** Supabase user for `Authorization: Bearer <access token>` (the Android app's session), verified by Supabase Auth. */
export async function bearerUser(req: Request) {
  const token = req.headers.get('authorization')?.match(/^Bearer (\S+)$/)?.[1]
  if (!token) return null
  const { data } = await createAdminClient().auth.getUser(token)
  return data.user ?? null
}
