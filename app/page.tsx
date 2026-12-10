import Image from 'next/image'
import Link from 'next/link'
import { redirect } from 'next/navigation'
import { unstable_cache } from 'next/cache'
import { getUser } from '../utils/supabase/server'
import { createAdminClient } from '../utils/supabase/admin'
import Brand from './brand'
import { Icon } from './icons'
import { AppIcon, Category, PLATFORMS, PlatformLogo, Reward, SeatBar, shortDate } from '@/app/(app)/ui'
import type { AppInfo } from '@/app/(app)/queries'
import logo from './logo.png'

const features = [
  ['Test', 'Join a table, install the app from Google Play and keep it for 14 days. The tea4tea phone app confirms it, and every verified test earns 1 credit.'],
  ['Host', 'Spend credits to open a table for your own app. One seat costs one credit.'],
  ['Ship', 'Get the real, opted-in testers Google Play asks new developer accounts for, without begging in group chats.'],
]

type OpenTable = { id: string; slug: string; seats: number; filled: number; created_at: string; app: AppInfo; owner: { demo: boolean } }

/** Open tables for signed-out visitors. RLS only lets signed-in users read tables, so this reads with the service key
 *  and passes on only what the card shows: no host names, no demo (Play review) tables. */
const openTables = unstable_cache(async () => {
  const { data } = await createAdminClient().from('tables')
    .select('id, slug, seats, filled, created_at, app:apps(name, package_name, icon_url, category), owner:profiles!tables_owner_id_fkey(demo)')
    .order('created_at', { ascending: false }).limit(40)
  return ((data ?? []) as unknown as OpenTable[]).filter(t => !t.owner?.demo && t.filled < t.seats).slice(0, 5) // + the "your app here" card = 6
}, ['landing-open-tables'], { revalidate: 60 })

/** Welcome-bonus spots left (first 15 accounts, supabase/014_credits.sql). */
const welcomeSpots = unstable_cache(async () => {
  const { data } = await createAdminClient().rpc('welcome_spots_left')
  return (data as number | null) ?? 0
}, ['welcome-spots'], { revalidate: 60 })

export default async function Landing() {
  const [user, tables, spots] = await Promise.all([getUser(), openTables(), welcomeSpots()]) // the list is cached, so this costs a signed-in visitor nothing
  if (user) redirect('/home')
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
            <span className="eyebrow"><i /> Android first · iOS, web &amp; desktop soon</span>
            <h1 className="display">Swap tests. Ship <em>sooner</em>.</h1>
            <p className="lede">tea4tea is a tester exchange for app makers. Test other people&apos;s apps to earn credits, then spend them on real testers for yours.</p>
            {spots > 0 && (
              // 15 seats at the welcome table: taken ones filled, the rest open
              <p className="spots">
                <span className="spots-gift"><Icon name="coin" size={16} />12 free credits</span>
                <span className="spots-dots" aria-hidden="true">{Array.from({ length: 15 }, (_, i) => <i key={i} className={i < 15 - spots ? 'taken' : undefined} />)}</span>
                <b>{spots} left</b>
                <span className="sr-only">: the first 15 developers get 12 free credits.</span>
              </p>
            )}
            <div className="row">
              <md-filled-button class="lg" href="/signup">Get started, it&apos;s free</md-filled-button>
              <md-outlined-button class="lg" href="/login">I have an account</md-outlined-button>
            </div>
            <div className="platform-row">
              {PLATFORMS.map(p => (
                <span key={p.id} className={p.live ? 'live' : undefined} title={`${p.store}${p.live ? '' : ' · soon'}`}>
                  <PlatformLogo id={p.id} size={32} />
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

        {tables.length > 0 && (
          <section className="landing-tables">
            <header className="lt-head">
              <div>
                <span className="lt-live"><i /> Live</span>
                <h2>Open tables</h2>
              </div>
              <md-filled-tonal-button href="/signup">See all</md-filled-tonal-button>
            </header>
            <div className="card-grid">
              {tables.map(t => (
                <Link key={t.id} href={`/tables/${t.slug}`} className="table-card">
                  <div className="app-line">
                    <AppIcon app={t.app} size={56} />
                    <div className="grow">
                      <Category id={t.app.category} />
                      <strong>{t.app.name}</strong>
                      <small>Opened {shortDate(t.created_at)}</small>
                    </div>
                    <span className="corner"><Reward /></span>
                  </div>
                  <SeatBar filled={t.filled} seats={t.seats} />
                </Link>
              ))}
              <Link href="/signup" className="table-card lt-yours">
                <span className="lt-plus"><Icon name="plus" size={24} /></span>
                <strong>Your app here</strong>
                <small>Host a table, get testers</small>
              </Link>
            </div>
          </section>
        )}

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
