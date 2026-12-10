import { getMyApps, getProfile } from '../../queries'
import CreateTableForm from './form'

/** The create-table form, or a nudge to import an app. Shared by the page and the modal (app/(app)/@modal). */
export default async function NewTableBody({ app }: { app?: string }) {
  const [apps, { credits }] = await Promise.all([getMyApps(), getProfile()])
  return apps.length ? (
    <CreateTableForm apps={apps} credits={credits} preselect={app} />
  ) : (
    <div className="empty">
      <h2>Import an app first</h2>
      <p className="muted">You can only host tables for apps in your Google Play Console.</p>
      <md-filled-button href="/profile?tab=apps&import=1">Add apps from Google Play</md-filled-button>
    </div>
  )
}
