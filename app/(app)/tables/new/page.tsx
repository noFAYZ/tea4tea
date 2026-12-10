import Link from 'next/link'
import { Icon } from '@/app/icons'
import NewTableBody from './body'

export const metadata = { title: 'New table · tea4tea' }

// Direct visits and reloads land here; in-app links open the same form as a modal (app/(app)/@modal/(.)tables/new).
export default async function NewTable({ searchParams }: { searchParams: Promise<{ app?: string }> }) {
  const { app } = await searchParams
  return (
    <main className="page">
      <div className="page-head">
        <Link href="/home" className="back"><Icon name="back" size={18} /> Home</Link>
        <h1 className="headline">Host a table</h1>
      </div>
      <NewTableBody app={app} />
    </main>
  )
}
