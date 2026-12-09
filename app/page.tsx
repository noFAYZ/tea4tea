import Image from 'next/image'
import Link from 'next/link'
import { redirect } from 'next/navigation'
import { getUser } from '../utils/supabase/server'
import Brand from './brand'
import { PLATFORMS, PlatformLogo } from '@/app/(app)/ui'
import logo from './logo.png'

const features = [
  ['Test', 'Join a table, install the app from Google Play and keep it for 14 days. The tea4tea phone app confirms it, and every verified test earns 1 credit.'],
  ['Host', 'Spend credits to open a table for your own app. One seat costs one credit.'],
  ['Ship', 'Get the real, opted-in testers Google Play asks new developer accounts for, without begging in group chats.'],
]

export default async function Landing() {
  if (await getUser()) redirect('/home')
  return (
    <>
      <header className="nav">
        <Brand />
        <md-text-button href="/login">Log in</md-text-button>
        <md-filled-button href="/signup">Sign up</md-filled-button>
      </header>

      <main>
        <section className="hero">
          <div className="hero-copy">
            <span className="badge"><i /> Android first · iOS, web &amp; desktop soon</span>
            <h1 className="display">Swap tests. Ship <em>sooner</em>.</h1>
            <p className="lede">tea4tea is a tester exchange for app makers. Test other people&apos;s apps to earn credits, then spend them on real testers for yours.</p>
            <div className="row">
              <md-filled-button class="lg" href="/signup">Get started, it&apos;s free</md-filled-button>
              <md-outlined-button class="lg" href="/login">I have an account</md-outlined-button>
            </div>
            <div className="platform-row">
              {PLATFORMS.map(p => (
                <span key={p.id} className={p.live ? 'live' : undefined} title={`${p.store}${p.live ? '' : ' · soon'}`}>
                  <PlatformLogo id={p.id} size={22} />
                </span>
              ))}
            </div>
          </div>
          <div className="hero-art" aria-hidden="true">
            <div className="blob" />
            <Steam />
            <Image src={logo} alt="" className="cups" priority sizes="(max-width: 860px) 80vw, 520px" />
          </div>
        </section>

        <section className="features">
          {features.map(([title, body], i) => (
            <article key={title} className="feature">
              <span className="num">0{i + 1}</span>
              <h2>{title}</h2>
              <p>{body}</p>
            </article>
          ))}
        </section>
      </main>

      <footer className="footer">© {new Date().getFullYear()} tea4tea · Brewed with care · <Link href="/privacy">Privacy</Link> · <Link href="/terms">Terms</Link></footer>
    </>
  )
}

function Steam() {
  return (
    <svg className="steam" viewBox="0 0 200 60" fill="none" strokeWidth="5" strokeLinecap="round">
      <path d="M34 55c-8-10 8-18 0-28s8-16 0-24" />
      <path d="M52 50c-6-8 6-14 0-22" />
      <path d="M158 55c-8-10 8-18 0-28s8-16 0-24" />
      <path d="M176 50c-6-8 6-14 0-22" />
    </svg>
  )
}
