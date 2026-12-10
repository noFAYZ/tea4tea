import { Icon } from '@/app/icons'
import { listImportable } from '@/utils/play'
import { importApps } from './actions'
import { AppIcon, PlatformLogo } from './ui'

export const IMPORT_HREF = '/profile?tab=apps&import=1'
// Google's account picker (prompt=select_account), then back to the import dialog.
const SWITCH_HREF = `/api/play?next=${encodeURIComponent(IMPORT_HREF)}`

/** Which Google account the list comes from, with a way to pick another. */
function Account({ email }: { email: string }) {
  return (
    <div className="play-account">
      <span className="play-account-dot" aria-hidden="true">{email[0]?.toUpperCase()}</span>
      <span className="grow">{email}</span>
      <a href={SWITCH_HREF}>Switch</a>
    </div>
  )
}

/** (i) button + popover listing what to enable before connecting. One per page (fixed id/anchor). */
export function PlayInfo() {
  return (
    <>
      <button type="button" className="info-btn" popoverTarget="play-info" aria-label="What Google Play access is needed">
        <Icon name="info" size={18} />
      </button>
      <div id="play-info" popover="auto" className="info-pop">
        <strong>Before connecting</strong>
        <p>Sign in with a Google account that can see your apps in Play Console (Users and permissions). tea4tea only reads your app list and store listings, and you can disconnect anytime.</p>
      </div>
    </>
  )
}

export function PlayConnect({ next }: { next: string }) {
  return (
    <div className="connect">
      <div className="connect-art"><PlatformLogo id="android" size={32} /></div>
      <p className="with-info"><strong>Connect Google Play Console</strong><PlayInfo /></p>
      <p className="muted">Sign in once with the Google account that owns your apps. We’ll import each app’s title, description, category and icon.</p>
      <md-filled-button href={`/api/play?next=${encodeURIComponent(next)}`}>Connect Google Play</md-filled-button>
    </div>
  )
}

/** Connect step if needed, otherwise the pick-and-import list. Slow (one Google call per app): render inside Suspense. */
export async function PlayImport({ userId }: { userId: string }) {
  let list: Awaited<ReturnType<typeof listImportable>>
  try {
    list = await listImportable(userId)
  } catch (e) {
    return <p className="note error">{(e as Error).message}</p>
  }
  if (!list) return <PlayConnect next={IMPORT_HREF} /> // not connected, or access revoked
  if (!list.apps.length) return <NoApps email={list.email} />

  return (
    <form action={importApps} className="import">
      <Account email={list.email} />
      <div className="pick-list">
        {list.apps.map(a => (
          <label key={a.packageName} className="pick-row">
            <AppIcon app={{ name: a.name, package_name: a.packageName, icon_url: a.iconUrl }} size={40} />
            <span className="grow">
              <strong>{a.name}</strong>
              <small className="mono">{a.packageName}</small>
            </span>
            {a.state === 'taken' ? <small className="soon">Listed by another account</small> : (
              <>
                {a.state === 'mine' && <small className="soon">Added · update</small>}
                <input type="checkbox" name="pkg" value={a.packageName} defaultChecked={a.state === 'new'} />
              </>
            )}
          </label>
        ))}
      </div>
      <div className="dialog-actions">
        <md-filled-button type="submit">Import selected</md-filled-button>
      </div>
    </form>
  )
}

/** The connected account sees no apps in Play Console. */
export function NoApps({ email }: { email: string }) {
  return (
    <div className="play-empty">
      <div className="play-empty-art" aria-hidden="true">
        <PlatformLogo id="android" size={30} />
        <span><Icon name="search" size={16} /></span>
      </div>
      <h3>No apps on this account</h3>
      <Account email={email} />
      <p className="play-hint">
        <Icon name="users" size={18} />
        <span>Pick the account in your Play Console, or have the owner invite this one under <b>Users and permissions</b>.</span>
      </p>
      <div className="play-empty-actions">
        <md-outlined-button href="https://play.google.com/console" target="_blank" has-icon trailing-icon>Open Play Console<Icon slot="icon" name="external" size={16} /></md-outlined-button>
        <md-filled-button href={SWITCH_HREF}>Use another account</md-filled-button>
      </div>
    </div>
  )
}
