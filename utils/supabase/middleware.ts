import { createServerClient } from '@supabase/ssr'
import { type NextRequest, NextResponse } from 'next/server'

// Refreshes the auth token on every request and writes it back to both request and response cookies.
export async function updateSession(request: NextRequest) {
  let response = NextResponse.next({ request })
  const supabase = createServerClient(process.env.NEXT_PUBLIC_SUPABASE_URL!, process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY!, {
    cookies: {
      getAll: () => request.cookies.getAll(),
      setAll(cookiesToSet) {
        cookiesToSet.forEach(({ name, value }) => request.cookies.set(name, value))
        response = NextResponse.next({ request })
        cookiesToSet.forEach(({ name, value, options }) => response.cookies.set(name, value, options))
      },
    },
  })
  // Don't remove: this call is what triggers the refresh.
  const { data } = await supabase.auth.getClaims()
  // Shared table links are public: signed out, /tables/<slug> shows app/t/[slug] at the same URL.
  const table = !data?.claims && request.nextUrl.pathname.match(/^\/tables\/([a-z0-9-]+)\/?$/i)
  if (table) {
    const rewrite = NextResponse.rewrite(new URL(`/t/${table[1]}`, request.url), { request })
    response.cookies.getAll().forEach(c => rewrite.cookies.set(c))
    return rewrite
  }
  return response
}
