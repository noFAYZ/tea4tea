import { Suspense } from 'react'
import Link from 'next/link'
import { redirect } from 'next/navigation'
import { getUser } from '@/utils/supabase/server'
import { Icon } from '@/app/icons'
import { deleteApp } from '../actions'
import { ConfirmAction, RouteModal } from '../dialogs'
import { IMPORT_HREF, PlayImport } from '../play'
import { getMyApps, getMyTables, listingUrl } from '../queries'
import { AppIcon, Chip, Note, TableCard } from '../ui'
import CategorySelect from './category-select'

export const metadata = { title: 'My apps · tea4tea' }

const TABS = { testing: 'Testing', hosting: 'Hosting', apps: 'Apps' }
type Tab = keyof typeof TABS

export default async function Profile({ searchParams }: { searchParams: Promise<{ error?: string; import?: string; tab?: string }> }) {
  const user = await getUser()
  if (!user) redirect('/login')
  const [{ error, import: importing, tab: q }, { joined, hosting }, apps] =
    await Promise.all([searchParams, getMyTables(), getMyApps()])
  const tab: Tab = q && q in TABS ? (q as Tab) : 'testing'
  const counts = { testing: joined.length, hosting: hosting.length, apps: apps.length }

  return (
    <main className="page">
      <h1 className="sr-only">My apps</h1>
      <div className="tab-row">
        <nav className="seg" aria-label="My apps sections">
          {(Object.keys(TABS) as Tab[]).map(k => (
            <Link key={k} href={k === 'testing' ? '/profile' : `/profile?tab=${k}`} scroll={false} aria-current={k === tab ? 'page' : undefined}>
              {TABS[k]}<span>{counts[k]}</span>
            </Link>
          ))}
        </nav>
        {tab === 'testing' && <md-text-button href="/tables">Find tables</md-text-button>}
        {tab === 'hosting' && <md-filled-tonal-button href="/tables/new" has-icon><Icon slot="icon" name="plus" />New table</md-filled-tonal-button>}
        {tab === 'apps' && <md-filled-tonal-button href={IMPORT_HREF} has-icon><Icon slot="icon" name="plus" />Add apps</md-filled-tonal-button>}
      </div>
      {!importing && <Note error={error} />}

      {tab === 'testing' && (joined.length ? (
        <div className="card-grid">{joined.map(t => <TableCard key={t.id} t={t} />)}</div>
      ) : (
        <Empty title="No tables joined yet" text="Join a table, test the app and earn a credit for each verified test." href="/tables" cta="Browse open tables" />
      ))}

      {tab === 'hosting' && (hosting.length ? (
        <div className="card-grid">{hosting.map(t => <TableCard key={t.id} t={t} />)}</div>
      ) : (
        <Empty title="Not hosting yet" text="Open a table for one of your apps and get real testers. One credit per seat." href="/tables/new" cta="Create a table" />
      ))}

      {tab === 'apps' && (apps.length ? (
        <div className="card-grid">
          {apps.map(a => (
            <article key={a.id} className="app-card">
              <div className="app-line">
                <AppIcon app={a} size={48} />
                <div>
                  <strong>{a.name}</strong>
                  <small className="mono">{a.package_name}</small>
                </div>
              </div>
              {a.short_description && <p className="app-desc">{a.short_description}</p>}
              <div className="chips">
                <CategorySelect id={a.id} value={a.category ?? null} />
                <Chip>{a.tables ? `${a.tables} table${a.tables > 1 ? 's' : ''}` : 'No tables yet'}</Chip>
              </div>
              <div className="row">
                <md-filled-tonal-button href={`/tables/new?app=${a.id}`}>Create table</md-filled-tonal-button>
                <md-text-button href={listingUrl(a.package_name)} target="_blank" has-icon trailing-icon>
                  Google Play
                  <Icon slot="icon" name="external" size={18} />
                </md-text-button>
                <ConfirmAction
                  label="Remove" confirm="Remove app" action={deleteApp.bind(null, a.id)}
                  title={`Remove ${a.name}?`}
                  body={a.tables
                    ? `Its ${a.tables > 1 ? `${a.tables} tables are` : 'table is'} deleted too: testers lose their progress, and seats nobody took come back as credits. You can add the app again from Google Play.`
                    : 'It disappears from your apps. You can add it again from Google Play anytime.'}
                />
              </div>
            </article>
          ))}
        </div>
      ) : (
        <Empty title="No apps yet" text="Connect your Google Play Console to pick the apps you want testers for." href={IMPORT_HREF} cta="Add apps from Google Play" />
      ))}

      {importing && (
        <RouteModal title="Add apps from Google Play" closeHref="/profile?tab=apps">
          <Note error={error} />
          <Suspense fallback={<p className="muted loading">Fetching your apps from Google Play…</p>}>
            <PlayImport userId={user.id} />
          </Suspense>
        </RouteModal>
      )}
    </main>
  )
}

function Empty({ title, text, href, cta }: { title: string; text: string; href: string; cta: string }) {
  return (
    <div className="empty">
      <h2>{title}</h2>
      <p className="muted">{text}</p>
      <md-filled-button href={href}>{cta}</md-filled-button>
    </div>
  )
}
