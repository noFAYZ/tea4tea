'use client'
import Link from 'next/link'
import { useActionState, useRef, useState } from 'react'
import { Icon } from '@/app/icons'
import { createTable } from '../../actions'
import type { MyApp } from '../../queries'
import { AppIcon, PLATFORMS, Tip } from '../../ui'

const seatOptions = [12, 15, 20, 25]
// Every imported app comes from Google Play, so the platform follows the app.
const platform = PLATFORMS[0]
// Same shapes the database accepts (supabase/008_groups.sql), so a typo is caught before the table is opened.
const GROUP_PATTERN = String.raw`\s*((https?://)?groups\.google\.com/\S+|[^@\s]+@[^@\s]+\.[A-Za-z]+)\s*`

/** One sheet: the app on top, a row per setting, the cost and the button pinned at the bottom. */
export default function CreateTableForm({ apps, credits, preselect }: { apps: MyApp[]; credits: number; preselect?: string }) {
  const [appId, setApp] = useState(apps.some(a => a.id === preselect) ? preselect! : apps[0].id)
  const [seats, setSeats] = useState(12)
  const [state, action, pending] = useActionState(createTable, null)
  const picker = useRef<HTMLDetailsElement>(null)
  const app = apps.find(a => a.id === appId)!
  const after = credits - seats

  return (
    <form className="host" action={action}>
      <details className="host-app" ref={picker}>
        <summary aria-label="Choose an app">
          <AppIcon app={app} size={52} platform={platform.id} />
          <span className="grow">
            <strong>{app.name}</strong>
            <small><img src={platform.logo} alt="" width={14} height={14} />{platform.label} · {platform.store}</small>
          </span>
          {apps.length > 1 && <span className="host-change">Change <Icon name="chevron" size={16} /></span>}
        </summary>
        <div className="host-apps" role="radiogroup" aria-label="App">
          {apps.map(a => (
            <label key={a.id} className="host-app-opt">
              <input type="radio" name="app" value={a.id} checked={appId === a.id}
                onChange={() => { setApp(a.id); picker.current?.removeAttribute('open') }} />
              <AppIcon app={a} size={32} platform={platform.id} />
              <span className="grow">{a.name}</span>
              {appId === a.id && <Icon name="check" size={18} />}
            </label>
          ))}
        </div>
      </details>

      <div className="host-rows">
        <div className="host-row">
          <span className="host-ico"><Icon name="users" size={20} /></span>
          <span className="host-label">
            <strong>Testers <Tip text="Google Play needs 12 testers opted in for 14 days before a new personal account can go to production." /></strong>
            <small>1 credit per seat</small>
          </span>
          <div className="seg" role="radiogroup" aria-label="Seats">
            {seatOptions.map(n => (
              <label key={n}>
                <input type="radio" name="seats" value={n} checked={seats === n} onChange={() => setSeats(n)} />
                {n}
              </label>
            ))}
          </div>
        </div>

        {/* Rows aren't <label>s: a label would hand clicks to the info button inside it. */}
        <div className="host-row">
          <span className="host-ico"><img src="/google-groups-icon.png" alt="" width={22} height={22} /></span>
          <span className="host-label">
            <strong><label htmlFor="host-group">Google Group</label> <Tip text="Testers join the group themselves, so you add one group to your closed test in Play Console instead of every email. You can add or change it later." /></strong>
            <small>Optional</small>
          </span>
          <input className="host-input" id="host-group" name="group" type="text" inputMode="email" autoComplete="off" spellCheck={false}
            placeholder="name@googlegroups.com" pattern={GROUP_PATTERN}
            title="The group’s email (name@googlegroups.com) or its groups.google.com link" />
        </div>

        <div className="host-row stack">
          <span className="host-ico"><Icon name="edit" size={20} /></span>
          <span className="host-label"><strong><label htmlFor="host-notes">Note for testers</label></strong><small>Optional · what should they try?</small></span>
          <textarea className="host-input" id="host-notes" name="notes" rows={2} maxLength={280} placeholder="e.g. Sign up, create a habit, try the reminder" />
        </div>
      </div>

      {(after < 0 || state?.error) && (
        <p className="note error" role="alert">
          {after < 0 ? <>You need {-after} more credits. <Link href="/home">Test an app</Link> to earn them.</> : state!.error}
        </p>
      )}
      <div className="host-foot">
        <span className="host-cost"><Icon name="coin" size={20} /><strong>{seats}</strong></span>
        <span className="grow"><b>credits</b><small>Balance {credits} → <span className={after < 0 ? 'neg' : ''}>{after}</span></small></span>
        <md-filled-button type="submit" disabled={after < 0 || pending}>{pending ? 'Opening…' : 'Open table'}</md-filled-button>
      </div>
    </form>
  )
}
