import { NextResponse, type NextRequest } from 'next/server'
import { connectFromSignIn } from '../../../utils/play'
import { createClient } from '../../../utils/supabase/server'
import { landing } from '../../../utils/landing'

// Google OAuth and email-confirmation links land here with a PKCE ?code= to swap for a session.
export async function GET(request: NextRequest) {
  const { searchParams, origin } = new URL(request.url)
  const code = searchParams.get('code')
  if (code) {
    const { data, error } = await (await createClient()).auth.exchangeCodeForSession(code)
    if (!error) {
      // Google sign-in also granted Play access → that's the Play connection, no separate Connect step.
      await connectFromSignIn(data.user.id, data.session.provider_token, data.session.provider_refresh_token)
      return NextResponse.redirect(`${origin}${await landing()}`)
    }
  }
  return NextResponse.redirect(`${origin}/login?error=${encodeURIComponent('Sign-in link is invalid or expired.')}`)
}
