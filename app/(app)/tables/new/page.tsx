import Link from 'next/link'
import { Icon } from '@/app/icons'
import { getMyApps, getProfile } from '../../queries'
import CreateTableForm from './form'

export const metadata = { title: 'New table · tea4tea' }

export default async function NewTable({ searchParams }: { searchParams: Promise<{ app?: string }> }) {
  const [{ app }, apps, { credits }] = await Promise.all([searchParams, getMyApps(), getProfile()])
  return (
    <main className="page">
      <div className="page-head">
        <Link href="/home" className="back"><Icon name="back" size={18} /> Home</Link>
        <h1 className="headline">Host a table</h1>
        <p className="muted">Pick an app and how many testers you want. One seat costs one credit.</p>
      </div>
      {apps.length ? (
        <CreateTableForm apps={apps} credits={credits} preselect={app} />
      ) : (
        <div className="empty">
          <h2>Import an app first</h2>
          <p className="muted">You can only host tables for apps in your Google Play Console.</p>
          <md-filled-button href="/profile?tab=apps&import=1">Add apps from Google Play</md-filled-button>
        </div>
      )}
    </main>
  )
}
