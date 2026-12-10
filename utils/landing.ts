import { cookies } from 'next/headers'

// A signed-out visitor who taps Join on a shared table (/t/[slug]) gets this cookie; sign-in, sign-up,
// the OAuth callback and the end of onboarding send them back to that table instead of /home.
export const NEXT_COOKIE = 'next_table'
const TABLE_PATH = /^\/tables\/[a-z0-9-]+$/

export async function sharedTable() {
  const v = (await cookies()).get(NEXT_COOKIE)?.value
  return v && TABLE_PATH.test(v) ? v : null
}

/** Where to go after signing in. ponytail: the cookie isn't cleared here (new users still pass /welcome, which clears it); it expires in an hour. */
export const landing = async () => (await sharedTable()) ?? '/home'

export async function rememberTable(slug: string) {
  (await cookies()).set(NEXT_COOKIE, `/tables/${slug}`, { maxAge: 3600, path: '/', httpOnly: true, sameSite: 'lax' })
}
