import { Icon } from '@/app/icons'
import { listImportable, PLAY_APIS } from '@/utils/play'
import { importApps } from './actions'
import { AppIcon, PlatformLogo } from './ui'

export const IMPORT_HREF = '/profile?tab=apps&import=1'

/** (i) button + popover listing what to enable before connecting. One per page (fixed id/anchor). */
export function PlayInfo() {
  return (
    <>
      <button type="button" className="info-btn" popoverTarget="play-info" aria-label="What Google Play access is needed">
        <Icon name="info" size={18} />
      </button>
      <div id="play-info" popover="auto" className="info-pop">
        <strong>Before connecting</strong>
        <p>These APIs must be enabled in the Google Cloud project behind tea4tea’s OAuth client:</p>
        <ul>{PLAY_APIS.map(a => <li key={a}>{a}</li>)}</ul>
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
  if (!list.apps.length) return <p className="muted">{list.email} can’t see any apps in Play Console. Connect another account from Settings.</p>

  return (
    <form action={importApps} className="import">
      <p className="muted">From <b>{list.email}</b></p>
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
