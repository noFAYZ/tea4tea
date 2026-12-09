import Link from 'next/link'
import { Icon } from '@/app/icons'
import { getTables, type Table } from '../queries'
import { TableCard } from '../ui'

export const metadata = { title: 'Tables · tea4tea' }

const tabs = {
  open: { label: 'Open', filter: (t: Table) => !t.mine && !t.myStatus, empty: ['No open tables', 'Check back soon, or host one for your own app.'] },
  joined: { label: 'Joined', filter: (t: Table) => !!t.myStatus, empty: ['You haven’t joined a table', 'Join an open table to test an app and earn a credit.'] },
  hosting: { label: 'Hosting', filter: (t: Table) => t.mine, empty: ['You’re not hosting yet', 'Tap + to open a table for one of your apps.'] },
}
type Tab = keyof typeof tabs

export default async function Tables({ searchParams }: { searchParams: Promise<{ tab?: string }> }) {
  const q = (await searchParams).tab
  const tab: Tab = q && q in tabs ? (q as Tab) : 'open'
  const all = await getTables()
  const list = all.filter(tabs[tab].filter)

  return (
    <main className="page">
      <h1 className="sr-only">Tables</h1>
      <nav className="seg center" aria-label="Filter tables">
        {(Object.keys(tabs) as Tab[]).map(k => (
          <Link key={k} href={k === 'open' ? '/tables' : `/tables?tab=${k}`} aria-current={k === tab ? 'page' : undefined}>
            {tabs[k].label}<span>{all.filter(tabs[k].filter).length}</span>
          </Link>
        ))}
      </nav>

      {list.length ? (
        <div className="card-grid">{list.map(t => <TableCard key={t.id} t={t} />)}</div>
      ) : (
        <div className="empty"><h2>{tabs[tab].empty[0]}</h2><p className="muted">{tabs[tab].empty[1]}</p></div>
      )}

      <Link href="/tables/new" className="fab" aria-label="Create a new table">
        <Icon name="plus" size={24} />
        <span>New table</span>
      </Link>
    </main>
  )
}
