import type { Metadata } from 'next'
import { notFound, redirect } from 'next/navigation'
import { cache } from 'react'
import Brand, { Avatar } from '@/app/brand'
import { joinFromShare } from '@/app/actions'
import { Icon } from '@/app/icons'
import ShareButton from '@/app/share-button'
import { createAdminClient } from '@/utils/supabase/admin'
import { getUser } from '@/utils/supabase/server'
import { UUID, listingUrl } from '../../(app)/queries'
import { AppIcon, Category, VERIFY_DAYS, daysSince } from '../../(app)/ui'
import type { AppInfo } from '../../(app)/queries'

// A shared table, for people who aren't signed in. The proxy shows this page at /tables/<slug> when there's no session.
// Admin client, so RLS stays signed-in-only: only these columns ever leave the server.
const getShared = cache(async (key: string) => {
  const { data } = await createAdminClient().from('tables')
    .select('id, slug, seats, filled, notes, created_at, app:apps(name, package_name, icon_url, category, description), owner:profiles!tables_owner_id_fkey(display_name, avatar_url)')
    .eq(UUID.test(key) ? 'id' : 'slug', key).maybeSingle()
  return data as unknown as {
    id: string; slug: string; seats: number; filled: number; notes: string | null; created_at: string
    app: AppInfo & { description: string | null }; owner: { display_name: string; avatar_url: string | null }
  } | null
})

export async function generateMetadata({ params }: { params: Promise<{ slug: string }> }): Promise<Metadata> {
  const t = await getShared((await params).slug)
  if (!t) return { title: 'Table not found · tea4tea' }
  const title = `Test ${t.app.name} · tea4tea`
  const description = `Help ${t.owner.display_name} with Google Play's closed test: keep ${t.app.name} installed ${VERIFY_DAYS} days and earn 1 credit.`
  return { title, description, openGraph: { title, description, images: t.app.icon_url ? [t.app.icon_url] : [] }, twitter: { card: 'summary' } }
}

export default async function SharedTable({ params }: { params: Promise<{ slug: string }> }) {
  const { slug } = await params
  const [t, user] = await Promise.all([getShared(slug), getUser()])
  if (!t) notFound()
  if (user || t.slug !== slug) redirect(`/tables/${t.slug}`)
  const left = t.seats - t.filled
  const age = daysSince(t.created_at)

  return (
    <>
      <header className="nav">
        <Brand />
        <md-text-button href="/login">Log in</md-text-button>
        <md-filled-button href="/signup">Sign up</md-filled-button>
      </header>
      <main className="page td">
        <div className="td-grid">
          <header className="td-head td-id">
            <AppIcon app={t.app} size={72} />
            <div className="td-name">
              <Category id={t.app.category} />
              <h1>{t.app.name}</h1>
            </div>
            <div className="td-links">
              <a className="td-store" href={listingUrl(t.app.package_name)} target="_blank" rel="noreferrer">
                <img src="/google-play-icon.svg" alt="" width={16} height={16} />Google Play<Icon name="external" size={13} />
              </a>
              <ShareButton slug={t.slug} title={t.app.name} />
            </div>
          </header>
          <section className="td-hero">
            <ul className="td-facts">
              <li><Icon name="users" size={18} /><b>{left > 0 ? left : 'Full'}</b><small>{left > 0 ? 'seats left' : `${t.seats} seats`}</small></li>
              <li><Icon name="clock" size={18} /><b>{VERIFY_DAYS} days</b><small>test</small></li>
              <li className="is-reward"><Icon name="coin" size={18} /><b>+1</b><small>credit</small></li>
            </ul>
            {t.notes && <blockquote className="td-note"><span>Note from the host</span><p>{t.notes}</p></blockquote>}
            {t.app.description && <div className="td-about"><h2>About {t.app.name}</h2><p>{t.app.description}</p></div>}
          </section>
          <aside className="td-side">
            <section className="td-card share-join">
              <div className="td-host">
                <Avatar user={{ name: t.owner.display_name, picture: t.owner.avatar_url ?? '' }} size={44} />
                <div className="grow"><small>Hosted by · opened {age === 0 ? 'today' : `${age}d ago`}</small><strong>{t.owner.display_name}</strong></div>
              </div>
              <p className="muted">Test it for {VERIFY_DAYS} days, earn a credit, spend it on testers for your app.</p>
              <form action={joinFromShare.bind(null, t.slug, 'signup')}>
                <md-filled-button type="submit" class="lg" disabled={left <= 0 || undefined}>{left > 0 ? 'Join this table' : 'Table is full'}</md-filled-button>
              </form>
              <form action={joinFromShare.bind(null, t.slug, 'login')}>
                <md-text-button type="submit">I have an account</md-text-button>
              </form>
            </section>
          </aside>
        </div>
      </main>
    </>
  )
}
