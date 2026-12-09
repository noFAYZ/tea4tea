'use client'
import Link from 'next/link'
import { useActionState, useState } from 'react'
import { Icon } from '@/app/icons'
import { createTable } from '../../actions'
import type { MyApp } from '../../queries'
import { AppIcon, PLATFORMS, PlatformLogo } from '../../ui'

const seatOptions = [12, 15, 20, 25]

export default function CreateTableForm({ apps, credits, preselect }: { apps: MyApp[]; credits: number; preselect?: string }) {
  const [appId, setApp] = useState(apps.some(a => a.id === preselect) ? preselect! : apps[0].id)
  const [seats, setSeats] = useState(12)
  const [state, action, pending] = useActionState(createTable, null)
  const app = apps.find(a => a.id === appId)!
  const after = credits - seats

  return (
    <form className="create" action={action}>
      <div className="create-main">
        <section className="panel">
          <h2 className="step-title"><span>1</span>Choose an app</h2>
          <div className="pick-list" role="radiogroup" aria-label="App">
            {apps.map(a => (
              <label key={a.id} className="pick-row">
                <AppIcon app={a} size={40} />
                <span className="grow"><strong>{a.name}</strong><small className="mono">{a.package_name}</small></span>
                <input type="radio" name="app" value={a.id} checked={appId === a.id} onChange={() => setApp(a.id)} />
              </label>
            ))}
          </div>
        </section>

        <section className="panel">
          <h2 className="step-title"><span>2</span>Platform</h2>
          <div className="platform-grid" role="radiogroup" aria-label="Platform">
            {PLATFORMS.map(p => (
              <label key={p.id} className="platform">
                <input type="radio" name="platform" value={p.id} defaultChecked={p.live} disabled={!p.live} />
                <PlatformLogo id={p.id} size={28} />
                {p.label}
                {!p.live && <small className="soon">Soon</small>}
              </label>
            ))}
            <label className="platform">
              <input type="radio" name="platform" value="web" disabled />
              <Icon name="globe" size={28} />
              Web
              <small className="soon">Soon</small>
            </label>
          </div>
        </section>

        <section className="panel">
          <h2 className="step-title"><span>3</span>Seats</h2>
          <div className="seat-chips" role="radiogroup" aria-label="Seats">
            {seatOptions.map(n => (
              <label key={n} className="seat-chip">
                <input type="radio" name="seats" value={n} checked={seats === n} onChange={() => setSeats(n)} />
                {n}
              </label>
            ))}
          </div>
          <p className="hint">
            <Icon name="users" size={18} />
            New Google Play developer accounts need at least 12 testers opted in for 14 days before going to production.
          </p>
        </section>

        <section className="panel">
          <h2 className="step-title"><span>4</span>Notes for testers <small className="muted">optional</small></h2>
          <md-outlined-text-field type="textarea" name="notes" rows={3} maxlength={280}
            label="What should testers focus on?" placeholder="e.g. Sign up, create a habit, try the reminder" />
        </section>
      </div>

      <aside className="panel summary">
        <h2 className="panel-title">Summary</h2>
        <div className="app-line"><AppIcon app={app} size={40} /><div><strong>{app.name}</strong><small>Android · Google Play</small></div></div>
        <dl className="rows">
          <div><dt>Seats</dt><dd>{seats}</dd></div>
          <div><dt>Cost</dt><dd>{seats} credits</dd></div>
          <div><dt>Your balance</dt><dd>{credits}</dd></div>
          <div className="total"><dt>After hosting</dt><dd className={after < 0 ? 'neg' : ''}>{after}</dd></div>
        </dl>
        {after < 0 ? (
          <p className="note error">You need {-after} more credits. <Link href="/tables">Test an app</Link> to earn them.</p>
        ) : state?.error ? (
          <p className="note error" role="alert">{state.error}</p>
        ) : null}
        <md-filled-button type="submit" class="lg block" disabled={after < 0 || pending}>
          {pending ? 'Opening…' : `Open table · ${seats} credits`}
        </md-filled-button>
      </aside>
    </form>
  )
}
