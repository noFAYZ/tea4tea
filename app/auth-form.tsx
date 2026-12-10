'use client'
import Image from 'next/image'
import Link from 'next/link'
import { useActionState } from 'react'
import { logIn, signUp, signInWithGoogle } from './actions'
import Brand from './brand'
import logo from './logo.png'

const copy = {
  login: { title: 'Welcome back', cta: 'Log in' },
  signup: { title: 'Create your account', cta: 'Create account' },
}

export default function AuthForm({ mode, error }: { mode: 'login' | 'signup'; error?: string }) {
  const isLogin = mode === 'login'
  const [state, formAction, pending] = useActionState(isLogin ? logIn : signUp, null)
  const err = state?.error ?? error
  const c = copy[mode]

  return (
    <main className="auth">
      <aside className="auth-art" aria-hidden="true">
        <Brand />
        <Image src={logo} alt="" className="cups" priority sizes="40vw" />
        <blockquote>“Pull up a chair.<br />The kettle&apos;s on.”</blockquote>
      </aside>

      <section className="auth-panel">
        <div className="auth-box">
          <div className="auth-mobile-brand"><Brand /></div>
          <h1 className="headline">{c.title}</h1>

          <form action={signInWithGoogle}>
            <md-outlined-button type="submit" class="lg block" has-icon>
              <svg slot="icon" viewBox="0 0 48 48" aria-hidden="true">
                <path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z"/>
                <path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z"/>
                <path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z"/>
                <path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z"/>
              </svg>
              Continue with Google
            </md-outlined-button>
            <small className="auth-hint">Also connects Google Play Console, so you can import your apps. Untick it on Google’s screen if you only test.</small>
          </form>

          <div className="or"><md-divider /><span>or with email</span><md-divider /></div>

          <form action={formAction} className="fields">
            {!isLogin && <md-outlined-text-field inputmode="" type="text" label="Name" name="name" required autocomplete="name" />}
            <md-outlined-text-field inputmode="" label="Email" name="email" type="email" required autocomplete="email" />
            <md-outlined-text-field inputmode=""
              label="Password" name="password" type="password" required
              minlength={isLogin ? undefined : 8}
              supporting-text={isLogin ? undefined : 'At least 8 characters'}
              autocomplete={isLogin ? 'current-password' : 'new-password'}
            />
            <md-filled-button type="submit" class="lg block" disabled={pending}>{pending ? 'One sec…' : c.cta}</md-filled-button>
          </form>

          {err && <p className="note error" role="alert">{err}</p>}
          {state?.message && <p className="note success" role="status">{state.message}</p>}

          <p className="legal-note">By continuing you agree to our <Link href="/terms">Terms</Link> and <Link href="/privacy">Privacy policy</Link>.</p>
          <p className="switch">
            {isLogin ? <>New here? <Link href="/signup">Create an account</Link></> : <>Already have an account? <Link href="/login">Log in</Link></>}
          </p>
        </div>
      </section>
    </main>
  )
}
