import Image from 'next/image'
import Link from 'next/link'
import { redirect } from 'next/navigation'
import { getUser } from '@/utils/supabase/server'
import logo from '@/app/logo.png'
import { getTables, type Table } from '../queries'
import { TableCard } from '../ui'

const tabs = {
  open: { label: 'Open', filter: (t: Table) => !t.mine && !t.myStatus, empty: ['No open tables', 'Check back soon, or host one for your own app.'] },
  joined: { label: 'Joined', filter: (t: Table) => !!t.myStatus, empty: ['You haven’t joined a table', 'Join an open table to test an app and earn a credit.'] },
  hosting: { label: 'Hosting', filter: (t: Table) => t.mine, empty: ['You’re not hosting yet', 'Tap + to open a table for one of your apps.'] },
}
type Tab = keyof typeof tabs

export default async function Home({ searchParams }: { searchParams: Promise<{ tab?: string }> }) {
  const user = await getUser()
  if (!user) redirect('/login')
  const [q, all] = await Promise.all([searchParams.then(p => p.tab), getTables()])
  const tab: Tab = q && q in tabs ? (q as Tab) : 'open'
  const list = all.filter(tabs[tab].filter)
  const first = user.name.split(/[\s@]/)[0]

  return (
    <main className="page">
      <section className="welcome">
        <div className="welcome-copy">
          <h1 className="headline">Welcome back, <em>{first}</em>.</h1>
          <div className="row">
            <md-filled-button href="/home">Find a table</md-filled-button>
            <md-outlined-button href="/tables/new">Host a table</md-outlined-button>
          </div>
        </div>
        <Image src={logo} alt="" className="cups" sizes="280px" />
      </section>

      <nav className="seg center" aria-label="Filter tables">
        {(Object.keys(tabs) as Tab[]).map(k => (
          <Link key={k} href={k === 'open' ? '/home' : `/home?tab=${k}`} scroll={false} aria-current={k === tab ? 'page' : undefined}>
            {tabs[k].label}<span>{all.filter(tabs[k].filter).length}</span>
          </Link>
        ))}
      </nav>

      {list.length ? (
        <div className="card-grid">{list.map(t => <TableCard key={t.id} t={t} />)}</div>
      ) : (
        <div className="empty"><h2>{tabs[tab].empty[0]}</h2><p className="muted">{tabs[tab].empty[1]}</p></div>
      )}
    </main>
  )
}
