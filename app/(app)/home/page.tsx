import { Suspense } from 'react'
import Image from 'next/image'
import { redirect } from 'next/navigation'
import { getUser } from '@/utils/supabase/server'
import logo from '@/app/logo.png'
import { getTables } from '../queries'
import { TableCard } from '../ui'
import { HostButton } from '../host'

export default async function Home() {
  const user = await getUser()
  if (!user) redirect('/login')
  const first = user.name.split(/[\s@]/)[0]

  return (
    <main className="page">
      <section className="welcome">
        <div className="welcome-copy">
          <h1 className="headline">Welcome back, <em>{first}</em>.</h1>
          <div className="row">
            <HostButton>Host a table</HostButton>
          </div>
        </div>
        <Image src={logo} alt="" className="cups" sizes="128px" />
      </section>

      <Suspense fallback={<ListSkeleton />}>
        <TableList />
      </Suspense>
    </main>
  )
}

async function TableList() {
  const all = await getTables()
  // Every table, yours (marked Hosting) and ones you joined included.
  // Seats left first; then hosts who test others' apps the most (giving back gets your table seen); then newest.
  const tables = [...all].sort((a, b) => Number(b.filled < b.seats) - Number(a.filled < a.seats) || (b.hostTests ?? 0) - (a.hostTests ?? 0))

  if (!tables.length) {
    return (
      <div className="empty">
        <h2>No open tables</h2>
        <p className="muted">Check back soon, or host one for your own app.</p>
      </div>
    )
  }

  return (
    <div className="tab-panel">
          <div className="card-grid">
      {tables.map(t => <TableCard key={t.id} t={t} />)}</div>
    </div>
  )
}

function ListSkeleton() {
  return <div className="skel" style={{ height: 320, borderRadius: 24 }} aria-busy="true" />
}