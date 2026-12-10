'use client'
import { useEffect, useRef, useState, useSyncExternalStore } from 'react'
import { usePathname } from 'next/navigation'
import { Icon } from '@/app/icons'
import { hostData } from './actions'
import CreateTableForm from './host-form'

// Host a table is a modal only: no page, no URL. Any HostButton opens it; it loads your apps and credits each time.
let state = { open: false, app: undefined as string | undefined, n: 0 }
const listeners = new Set<() => void>()
const set = (p: Partial<typeof state>) => { state = { ...state, ...p }; listeners.forEach(f => f()) }
const useHost = () => useSyncExternalStore(f => { listeners.add(f); return () => listeners.delete(f) }, () => state, () => state)

/** Opens Host a table, with [app] picked if given. */
export function HostButton({ app, tonal, children }: { app?: string; tonal?: boolean; children: React.ReactNode }) {
  const open = () => set({ open: true, app, n: state.n + 1 })
  return tonal
    ? <md-filled-tonal-button type="button" has-icon onClick={open}><Icon slot="icon" name="plus" size={18} />{children}</md-filled-tonal-button>
    : <md-filled-button type="button" onClick={open}>{children}</md-filled-button>
}

type Data = Awaited<ReturnType<typeof hostData>> | 'error' | null

/** Mounted once in the app layout. */
export function HostDialog() {
  const { open, app, n } = useHost()
  const ref = useRef<HTMLDialogElement>(null)
  const [data, setData] = useState<Data>(null)
  const path = usePathname()
  useEffect(() => { set({ open: false }) }, [path]) // creating a table opens its page: the modal goes away

  useEffect(() => {
    if (!open) return
    ref.current?.showModal()
    let live = true
    hostData().then(d => live && setData(d), () => live && setData('error'))
    return () => { live = false; setData(null) }
  }, [open, n])

  if (!open) return null
  return (
    <dialog ref={ref} className="sheet wide" onClose={() => set({ open: false })} aria-label="Host a table">
      <div className="sheet-head">
        <h2>Host a table</h2>
        <button type="button" className="info-btn" aria-label="Close" onClick={() => ref.current?.close()}><Icon name="close" size={20} /></button>
      </div>
      {data === 'error' ? <p className="chat-error" role="alert">Couldn’t load your apps. Close and try again.</p>
        : !data ? (
          <div className="host" aria-busy="true">
            <div className="skel" style={{ height: 88, borderRadius: 24 }} />
            <div className="skel" style={{ height: 220, borderRadius: 24 }} />
            <div className="skel" style={{ height: 64, borderRadius: 22 }} />
          </div>
        ) : data.apps.length ? <CreateTableForm key={n} apps={data.apps} credits={data.credits} preselect={app} /> : (
          <div className="empty">
            <h2>Import an app first</h2>
            <p className="muted">You can only host tables for apps in your Google Play Console.</p>
            <md-filled-button href="/profile?tab=apps&import=1">Add apps from Google Play</md-filled-button>
          </div>
        )}
    </dialog>
  )
}
