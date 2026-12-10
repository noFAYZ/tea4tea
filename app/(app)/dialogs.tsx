'use client'
import { useEffect, useRef } from 'react'
import { usePathname, useRouter } from 'next/navigation'
import { Icon, type IconName } from '@/app/icons'

/** Text button that opens a confirm dialog; confirming submits the (server) action. */
export function ConfirmAction({ label, title, body, confirm, action, icon }: {
  label: string; title: string; body: string; confirm: string; action: () => Promise<void>; icon?: IconName
}) {
  const ref = useRef<HTMLDialogElement>(null)
  return (
    <>
      {icon
        ? <button type="button" className="info-btn danger" aria-label={label} title={label} onClick={() => ref.current?.showModal()}><Icon name={icon} size={20} /></button>
        : <md-text-button type="button" onClick={() => ref.current?.showModal()}>{label}</md-text-button>}
      <dialog ref={ref} className="sheet">
        <form action={action} onSubmit={() => ref.current?.close()}>
          <h2>{title}</h2>
          <p className="muted">{body}</p>
          <div className="dialog-actions">
            <md-text-button type="button" onClick={() => ref.current?.close()}>Cancel</md-text-button>
            <md-filled-button type="submit" class="danger">{confirm}</md-filled-button>
          </div>
        </form>
      </dialog>
    </>
  )
}

/** Modal that is open while it's rendered (URL-driven, e.g. ?import=1); closing goes to `closeHref`. */
export function RouteModal({ title, closeHref, children }: { title: string; closeHref: string; children: React.ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)
  const router = useRouter()
  useEffect(() => { ref.current?.showModal() }, [])
  return (
    <dialog ref={ref} className="sheet wide" onClose={() => router.replace(closeHref, { scroll: false })}>
      <div className="sheet-head">
        <h2>{title}</h2>
        <button type="button" className="info-btn" aria-label="Close" onClick={() => ref.current?.close()}>
          <Icon name="close" size={20} />
        </button>
      </div>
      {children}
    </dialog>
  )
}

/** Modal for an intercepted route: open while rendered; closing goes back to the page underneath. */
/** [exit]: where closing goes when there's no in-app page to go back to (a direct visit or reload). */
export function BackModal({ path, title, exit, children }: { path: string; title: string; exit?: string; children: React.ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)
  const router = useRouter()
  // A slot keeps its last page after client navigation, so the modal hides itself once the URL moves on
  // (e.g. after opening the table). No [...catchAll] in the slot: inside the (app) group it claimed /login.
  const here = usePathname() === path
  useEffect(() => { if (here) ref.current?.showModal() }, [here])
  if (!here) return null
  return (
    <dialog ref={ref} className="sheet wide" onClose={() => exit ? router.replace(exit) : router.back()} aria-label={title}>
      <div className="sheet-head">
        <h2>{title}</h2>
        <button type="button" className="info-btn" aria-label="Close" onClick={() => ref.current?.close()}>
          <Icon name="close" size={20} />
        </button>
      </div>
      {children}
    </dialog>
  )
}
