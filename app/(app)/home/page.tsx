import Image from 'next/image'
import Link from 'next/link'
import { redirect } from 'next/navigation'
import { getUser } from '@/utils/supabase/server'
import logo from '@/app/logo.png'
import { getMyTables, getTables, type TesterStatus } from '../queries'
import { TableCard } from '../ui'

// Active tests first, then finished ones; removed seats aren't worth a spot on Home.
const order: Partial<Record<TesterStatus, number>> = { installed: 0, joined: 1, verified: 2 }

export default async function Home() {
  const user = await getUser()
  if (!user) redirect('/login')
  const [tables, { joined }] = await Promise.all([getTables(), getMyTables()])
  const first = user.name.split(/[\s@]/)[0]
  const open = tables.filter(t => !t.mine && !t.myStatus && t.filled < t.seats).slice(0, 3)
  const mine = joined.filter(t => t.myStatus! in order).sort((a, b) => order[a.myStatus!]! - order[b.myStatus!]!).slice(0, 3)

  return (
    <main className="page">
      <section className="welcome">
        <div className="welcome-copy">
          <h1 className="headline">Welcome back, <em>{first}</em>.</h1>
          <div className="row">
            <md-filled-button href="/tables">Find a table</md-filled-button>
            <md-outlined-button href="/tables/new">Host a table</md-outlined-button>
          </div>
        </div>
        <Image src={logo} alt="" className="cups" sizes="280px" />
      </section>

      {mine.length > 0 && (
        <section>
          <div className="section-head">
            <h2>Your tests</h2>
            <Link href="/tables?tab=joined" className="see-all">See all</Link>
          </div>
          <div className="card-grid">{mine.map(t => <TableCard key={t.id} t={t} />)}</div>
        </section>
      )}

      <section>
        <div className="section-head">
          <h2>Open tables</h2>
          <Link href="/tables" className="see-all">See all</Link>
        </div>
        {open.length
          ? <div className="card-grid">{open.map(t => <TableCard key={t.id} t={t} />)}</div>
          : <div className="empty"><h2>No open tables right now</h2><p className="muted">Be the first: host a table for your app.</p></div>}
      </section>
    </main>
  )
}
