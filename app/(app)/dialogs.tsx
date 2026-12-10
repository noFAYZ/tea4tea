'use client'
import { useEffect, useRef } from 'react'
import { useRouter } from 'next/navigation'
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
