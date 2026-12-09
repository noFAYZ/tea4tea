import { createServerClient } from '@supabase/ssr'
import { cookies } from 'next/headers'
import { cache } from 'react'

export async function createClient() {
  const cookieStore = await cookies()
  return createServerClient(process.env.NEXT_PUBLIC_SUPABASE_URL!, process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY!, {
    cookies: {
      getAll: () => cookieStore.getAll(),
      setAll(cookiesToSet) {
        try {
          cookiesToSet.forEach(({ name, value, options }) => cookieStore.set(name, value, options))
        } catch {
          // Called from a Server Component: safe to ignore, proxy.ts refreshes the session.
        }
      },
    },
  })
}

/** Verified user claims, or null. getClaims() checks the JWT signature, unlike getSession(). Cached per request. */
export const getUser = cache(async () => {
  const { data } = await (await createClient()).auth.getClaims()
  if (!data) return null
  const meta = data.claims.user_metadata ?? {}
  const email = data.claims.email ?? ''
  return {
    id: data.claims.sub,
    email,
    // display_name is ours (settings page); full_name/name come from Google and are rewritten on each Google sign-in.
    name: (meta.display_name || meta.full_name || meta.name || email) as string,
    picture: (meta.avatar_url ?? '') as string,
    provider: data.claims.app_metadata?.provider ?? 'email',
  }
})

export type User = NonNullable<Awaited<ReturnType<typeof getUser>>>
