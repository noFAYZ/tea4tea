import { Suspense } from 'react'
import Image from 'next/image'
import { redirect } from 'next/navigation'
import { getUser } from '@/utils/supabase/server'
import logo from '@/app/logo.png'
import { getTables, type Table } from '../queries'
import { TableCard } from '../ui'
import TabPanels from '../tabs'

const tabs = {
  open: { label: 'Open', href: '/home', empty: ['No open tables', 'Check back soon, or host one for your own app.'] },
  joined: { label: 'Joined', href: '/home?tab=joined', empty: ['You haven’t joined a table', 'Join an open table to test an app and earn a credit.'] },
}
type Tab = keyof typeof tabs

export default async function Home({ searchParams }: { searchParams: Promise<{ tab?: string }> }) {
  const user = await getUser()
  if (!user) redirect('/login')
  const first = user.name.split(/[\s@]/)[0]

  return (
    <main className="page">
      <section className="welcome">
        <div className="welcome-copy">
          <h1 className="headline">Welcome back, <em>{first}</em>.</h1>
          <div className="row">
            <md-filled-button href="/tables/new">Host a table</md-filled-button>
          </div>
        </div>
        <Image src={logo} alt="" className="cups" sizes="128px" />
      </section>

      <Suspense fallback={<ListSkeleton />}>
        <TableTabs tab={searchParams.then(p => p.tab)} />
      </Suspense>
    </main>
  )
}

async function TableTabs({ tab: q }: { tab: Promise<string | undefined> }) {
  const [tab, all] = await Promise.all([q, getTables()])
  // One pass: your own tables live under My apps → Hosting.
  const lists: Record<Tab, Table[]> = { open: [], joined: [] }
  for (const t of all) if (t.myStatus) lists.joined.push(t); else if (!t.mine) lists.open.push(t)
  const keys = Object.keys(tabs) as Tab[]
  return (
    <TabPanels
      label="Filter tables" initial={tab && tab in tabs ? tab : 'open'}
      tabs={keys.map(k => ({ key: k, label: tabs[k].label, count: lists[k].length, href: tabs[k].href }))}
      panels={Object.fromEntries(keys.map(k => [k, lists[k].length
        ? <div className="card-grid">{lists[k].map(t => <TableCard key={t.id} t={t} />)}</div>
        : <div className="empty"><h2>{tabs[k].empty[0]}</h2><p className="muted">{tabs[k].empty[1]}</p></div>]))}
    />
  )
}

function ListSkeleton() {
  return (
    <div className="tab-layout" aria-busy="true">
      <div className="skel" style={{ height: 104, borderRadius: 22 }} />
      <div className="skel" style={{ height: 320, borderRadius: 24 }} />
    </div>
  )
}
