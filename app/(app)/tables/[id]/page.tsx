import Link from 'next/link'
import { notFound } from 'next/navigation'
import { Avatar } from '@/app/brand'
import { Icon } from '@/app/icons'
import { deleteTable, joinTable, leaveTable, rejectTester, setTableGroup } from '../../actions'
import { ConfirmAction } from '../../dialogs'
import GetApp from '../../link-phone'
import { getDevices, getPlayEmail, getTable, groupUrl, testingUrl, type TesterStatus } from '../../queries'
import { AppIcon, Category, Note, ProgressRing, StatusChip, TestProgress, VERIFY_DAYS, shortDate, statusHint } from '../../ui'
import CopyEmails from './copy-emails'

type T = NonNullable<Awaited<ReturnType<typeof getTable>>>

export default async function TableDetail({ params, searchParams }: {
  params: Promise<{ id: string }>
  searchParams: Promise<{ error?: string }>
}) {
  const [{ id }, { error }] = await Promise.all([params, searchParams])
  const t = await getTable(id)
  if (!t) notFound()

  return (
    <main className="page">
      <div className="page-head">
        <Link href={t.mine ? '/home?tab=hosting' : t.myStatus ? '/home?tab=joined' : '/home'} className="back">
          <Icon name="back" size={18} /> Tables
        </Link>
      </div>
      <Note error={error} />

      <div className="detail">
        <section className="panel">
          <div className="app-line big">
            <AppIcon app={t.app} size={72} />
            <div>
              <Category id={t.app.category} />
              <h1 className="headline">{t.app.name}</h1>
              <small className="mono">{t.app.package_name}</small>
            </div>
          </div>
          <div className="host">
            <Avatar user={{ name: t.owner.display_name, picture: '' }} size={32} />
            <span>Hosted by <b>{t.mine ? 'you' : t.owner.display_name}</b> · opened {shortDate(t.created_at)}</span>
          </div>
          <div className="facts">
            {!t.mine && (
              <div className="fact reward-fact">
                <span>Reward</span>
                <b><Icon name="coin" size={22} />+1 credit</b>
                <small>when verified</small>
              </div>
            )}
            <div className="fact">
              <span>Seats</span>
              <b>{t.seats - t.filled ? `${t.seats - t.filled} left` : 'Full'}</b>
              <small>{t.filled} of {t.seats} taken</small>
              <div className="bar" aria-hidden="true"><i style={{ width: `${(t.filled / t.seats) * 100}%` }} /></div>
            </div>
            {t.myStatus ? (
              <div className={`fact status-fact is-${t.myStatus}`}>
                <span>Your test</span>
                <div className="fact-status"><ProgressRing s={t.myStatus} streak={t.myStreak} size={40} /><StatusChip s={t.myStatus} /></div>
                <small>{statusHint(t.myStatus, t.myStreak)}</small>
              </div>
            ) : !t.mine && (
              <div className="fact">
                <span>Commitment</span>
                <b>{VERIFY_DAYS} days</b>
                <small>keep it installed</small>
              </div>
            )}
          </div>
          {t.app.description && (
            <details className="disclosure about">
              <summary>About the app</summary>
              <p>{t.app.description}</p>
            </details>
          )}
          {t.notes && (
            <div className="notes">
              <h3>Notes from the host</h3>
              <p>{t.notes}</p>
            </div>
          )}
        </section>

        {t.mine ? <OwnerView t={t} /> : <TesterView t={t} />}
      </div>
    </main>
  )
}

function ExternalButton({ href, children }: { href: string; children: React.ReactNode }) {
  return (
    <md-outlined-button href={href} target="_blank" has-icon trailing-icon>
      {children}
      <Icon slot="icon" name="external" size={18} />
    </md-outlined-button>
  )
}

async function TesterView({ t }: { t: T }) {
  const full = t.filled >= t.seats
  const s = t.myStatus
  const [devices, playEmail] = s ? await Promise.all([getDevices(), getPlayEmail()]) : [[], '']
  const linked = devices.length > 0
  // Active step: 0 join · 1 link phone · 2 opt in & install · 3 keep it 14 days · 5 all done · -1 removed (no actions)
  const current = !s ? 0 : s === 'rejected' ? -1 : s === 'verified' ? 5 : s === 'installed' ? 3 : linked ? 2 : 1
  const steps: [string, React.ReactNode, React.ReactNode][] = [
    ['Join the table', full && !s ? 'This table is full. Check back later or find another one.' : 'Grab a seat. Seats are first come, first served.',
      !full && <form action={joinTable.bind(null, t.id)}><md-filled-button type="submit">Join table</md-filled-button></form>],
    ['Get the tea4tea Android app', 'Sign in with this account on your phone. It confirms your installs by itself, so there’s nothing to report. It only looks at apps from your tables.',
      <GetApp />],
    t.group_email
      ? ['Join the group, opt in & install', <>Join the host’s Google Group with the Google account you use on Google Play: that gives you access right away. Then opt in and install the app from Google Play.</>,
        <><ExternalButton href={groupUrl(t.group_email)}>Join the group</ExternalButton><ExternalButton href={testingUrl(t.app.package_name)}>Open testing link</ExternalButton></>]
      : ['Opt in & install', <>The host adds <b>{playEmail}</b> to their tester list (<Link href="/settings#testing">change</Link>). Then opt in with that Google account and install the app from Google Play.</>,
        <ExternalButton href={testingUrl(t.app.package_name)}>Open testing link</ExternalButton>],
    [`Keep it installed for ${VERIFY_DAYS} days`, <>Use the app now and then and keep it installed. A gap of more than 2 days starts the count again.{s === 'installed' && <TestProgress s={s} streak={t.myStreak} />}</>, null],
    ['Get your credit', 'After 14 days in a row you’re verified and 1 credit lands in your balance.', null],
  ]
  return (
    <section className="panel">
      <h2 className="panel-title">How it works</h2>
      <ol className="steps">
        {steps.map(([title, body, action], i) => {
          const state = i < current ? 'done' : i === current ? 'current' : 'upcoming'
          return (
            <li key={title} className={state}>
              <span className="dot">{state === 'done' ? <Icon name="check" size={18} /> : i + 1}</span>
              <div>
                <h3>{title}</h3>
                <div className="step-body">{body}</div>
                {state === 'current' && action && <div className="actions">{action}</div>}
              </div>
            </li>
          )
        })}
      </ol>
      {t.myStatus === 'verified' && <p className="note success"><b>Verified!</b> 1 credit was added to your balance.</p>}
      {t.myStatus === 'rejected' && <p className="note error">The host removed you from this table, so no credit was added.</p>}
      {s && s !== 'verified' && (
        <div className="setting-row danger">
          <span className="row-icon"><Icon name="logout" size={20} /></span>
          <div className="grow">
            <strong>Leave table</strong>
            <small>{s === 'rejected' ? 'Clear it from your tables.' : 'Your seat opens up for someone else.'}</small>
          </div>
          <ConfirmAction
            label="Leave" confirm="Leave table" action={leaveTable.bind(null, t.id)}
            title={`Leave ${t.app.name}?`}
            body={s === 'installed' ? 'Your progress so far is lost and you won’t earn the credit. You can uninstall the app afterwards.' : 'You can join again later if a seat is free.'}
          />
        </div>
      )}
    </section>
  )
}

function DeleteTable({ t }: { t: T }) {
  const refund = t.seats - t.members.length // seats nobody ever took
  const active = t.members.filter(m => m.status === 'joined' || m.status === 'installed').length
  return (
    <div className="setting-row danger">
      <span className="row-icon"><Icon name="close" size={20} /></span>
      <div className="grow">
        <strong>Delete table</strong>
        <small>{refund ? `${refund} unused seat${refund > 1 ? 's' : ''} come${refund > 1 ? '' : 's'} back as credits.` : 'All seats were used, so nothing is refunded.'}</small>
      </div>
      <ConfirmAction
        label="Delete" confirm="Delete table" action={deleteTable.bind(null, t.id)}
        title={`Delete the ${t.app.name} table?`}
        body={`${active ? `${active} tester${active > 1 ? 's are' : ' is'} still testing and will lose their progress. ` : ''}You get ${refund} credit${refund === 1 ? '' : 's'} back for seats nobody took. This can’t be undone.`}
      />
    </div>
  )
}

function OwnerView({ t }: { t: T }) {
  const count = (s: TesterStatus) => t.members.filter(m => m.status === s).length
  return (
    <section className="panel">
      <h2 className="panel-title">Testers</h2>
      <div className="mini-stats">
        <div><b>{count('installed')}</b><span>Testing</span></div>
        <div><b>{count('verified')}</b><span>Verified</span></div>
        <div><b>{t.seats - t.filled}</b><span>Open seats</span></div>
      </div>
      <form action={setTableGroup.bind(null, t.id)} className="group-form">
        <strong>Google Group <span className="muted">· optional</span></strong>
        <small className="muted">
          {t.group_email
            ? <>In Play Console, add <b>{t.group_email}</b> to your closed test’s testers. Testers join it themselves and can opt in straight away.</>
            : 'Testers join it themselves, so you add one group in Play Console instead of every email. Let anyone join the group.'}
        </small>
        <div className="row">
          <md-outlined-text-field name="group" label="Group email or link" value={t.group_email ?? ''} placeholder="my-testers@googlegroups.com" />
          <md-filled-tonal-button type="submit">Save</md-filled-tonal-button>
        </div>
      </form>
      <p className="hint">
        <Icon name="users" size={18} />
        {t.group_email ? 'Testers who don’t join the group: add their emails' : 'Add these emails'} to your closed test’s tester list in Play Console so the opt-in link works for them.
        Each tester’s phone confirms the install daily; after {VERIFY_DAYS} days in a row they’re verified.
      </p>
      <div><CopyEmails emails={t.emails} /></div>
      {t.members.length ? (
        <ul className="people">
          {t.members.map(m => (
            <li key={m.user_id}>
              <Avatar user={{ name: m.profile.display_name, picture: m.profile.avatar_url }} size={36} />
              <div className="grow">
                <span>{m.profile.display_name}</span>
                {m.status !== 'rejected' && <TestProgress s={m.status} streak={m.streak_start} />}
              </div>
              <StatusChip s={m.status} />
              {(m.status === 'joined' || m.status === 'installed') && (
                <ConfirmAction
                  label="Remove" confirm="Remove tester" action={rejectTester.bind(null, t.id, m.user_id)}
                  title={`Remove ${m.profile.display_name}?`}
                  body="Their seat opens up for someone else. Use this for testers who never opted in or stopped testing. Seats aren’t refunded."
                />
              )}
            </li>
          ))}
        </ul>
      ) : (
        <p className="muted">No testers yet. Your table is listed under Open tables.</p>
      )}
      <DeleteTable t={t} />
    </section>
  )
}
