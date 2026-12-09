import Link from 'next/link'
import { notFound } from 'next/navigation'
import { Avatar } from '@/app/brand'
import { Icon } from '@/app/icons'
import { deleteTable, joinTable, leaveTable, rejectTester, setTableGroup } from '../../actions'
import { ConfirmAction } from '../../dialogs'
import GetApp from '../../link-phone'
import { getDevices, getPlayEmail, getTable, groupUrl, listingUrl, testingUrl, type TesterStatus } from '../../queries'
import { AppIcon, Category, Note, ProgressRing, VERIFY_DAYS, shortDate, statusHint, testDays } from '../../ui'
import CopyEmails from './copy-emails'

type T = NonNullable<Awaited<ReturnType<typeof getTable>>>

export default async function TableDetail({ params, searchParams }: {
  params: Promise<{ id: string }>
  searchParams: Promise<{ error?: string }>
}) {
  const [{ id }, { error }] = await Promise.all([params, searchParams])
  const t = await getTable(id)
  if (!t) notFound()
  const left = t.seats - t.filled

  return (
    <main className="page td">
      <Link href={t.mine ? '/home?tab=hosting' : t.myStatus ? '/home?tab=joined' : '/home'} className="back">
        <Icon name="back" size={18} /> Tables
      </Link>
      <Note error={error} />

      {/* The app's own icon, blurred, tints the corner of the card. */}
      <section className="td-hero" style={t.app.icon_url ? { '--icon': `url("${t.app.icon_url}")` } as React.CSSProperties : undefined}>
        <div className="td-id">
          <AppIcon app={t.app} size={64} />
          <div className="td-name">
            <Category id={t.app.category} />
            <h1>{t.app.name}</h1>
            <span className="td-by">
              <Avatar user={{ name: t.owner.display_name, picture: '' }} size={18} />
              {t.mine ? 'Your table' : t.owner.display_name} · {shortDate(t.created_at)}
            </span>
          </div>
        </div>
        <div className="td-chips">
          {!t.mine && <span className="td-chip reward"><Icon name="coin" size={15} />+1 credit</span>}
          <span className="td-chip">
            <i className="pie" style={{ '--p': t.filled / t.seats } as React.CSSProperties} aria-hidden="true" />
            {left ? `${left} of ${t.seats} seats left` : 'Full'}
          </span>
          <span className="td-chip"><Icon name="clock" size={15} />{VERIFY_DAYS} days</span>
          <a className="td-chip link" href={listingUrl(t.app.package_name)} target="_blank" rel="noreferrer">
            Google Play <Icon name="external" size={13} />
          </a>
        </div>
        {t.notes && <p className="td-note">{t.notes}</p>}
        {t.app.description && (
          <details className="td-about">
            <summary>About {t.app.name}</summary>
            <p>{t.app.description}</p>
          </details>
        )}
      </section>

      {t.mine ? <OwnerView t={t} /> : <TesterView t={t} />}
    </main>
  )
}

function ExternalButton({ href, children, filled }: { href: string; children: React.ReactNode; filled?: boolean }) {
  const inner = <>{children}<Icon slot="icon" name="external" size={18} /></>
  return filled
    ? <md-filled-button href={href} target="_blank" has-icon trailing-icon>{inner}</md-filled-button>
    : <md-outlined-button href={href} target="_blank" has-icon trailing-icon>{inner}</md-outlined-button>
}

const STEPS = ['Join', 'Get app', 'Opt in', `${VERIFY_DAYS} days`, 'Credit']

async function TesterView({ t }: { t: T }) {
  const full = t.filled >= t.seats
  const s = t.myStatus
  const [devices, playEmail] = s ? await Promise.all([getDevices(), getPlayEmail()]) : [[], '']
  // Active step: 0 join · 1 get the app · 2 opt in & install · 3 keep it 14 days · 5 all done · -1 removed
  const current = !s ? 0 : s === 'rejected' ? -1 : s === 'verified' ? 5 : s === 'installed' ? 3 : devices.length ? 2 : 1
  const days = s ? testDays(s, t.myStreak) : 0

  // What to do now: one short line and its buttons.
  const now: [string, React.ReactNode, React.ReactNode] | null =
    current === 0 ? [full ? 'This table is full' : 'Grab a seat', full ? 'Check back later or find another one.' : 'First come, first served.',
      !full && <form action={joinTable.bind(null, t.id)}><md-filled-button type="submit">Join table</md-filled-button></form>]
    : current === 1 ? ['Get the tea4tea app', 'Sign in on your phone. It confirms your install by itself.', <GetApp key="app" />]
    : current === 2 ? (t.group_email
      ? ['Join the group, then opt in', 'Use the Google account you have on Google Play.',
        <><ExternalButton filled href={groupUrl(t.group_email)}>Join the group</ExternalButton><ExternalButton href={testingUrl(t.app.package_name)}>Opt in & install</ExternalButton></>]
      : ['Opt in & install', <>The host adds <b>{playEmail}</b> (<Link href="/settings#testing">change</Link>), then you opt in.</>,
        <ExternalButton filled href={testingUrl(t.app.package_name)}>Opt in & install</ExternalButton>])
    : null

  return (
    <section className="td-card">
      {s && s !== 'joined' && (
        <div className="td-progress">
          <ProgressRing s={s} streak={t.myStreak} size={60} />
          <div>
            <strong>{s === 'verified' ? 'Verified · +1 credit' : s === 'rejected' ? 'Removed by the host' : `${VERIFY_DAYS - days} days to go`}</strong>
            <small>{s === 'installed' ? 'More than 2 days without a check restarts the count.' : s === 'verified' ? 'The credit is in your balance.' : 'No credit for this table.'}</small>
            {s !== 'rejected' && (
              <div className="segs" aria-hidden="true">
                {Array.from({ length: VERIFY_DAYS }, (_, i) => <i key={i} className={i < days || s === 'verified' ? 'on' : undefined} />)}
              </div>
            )}
          </div>
        </div>
      )}

      {current >= 0 && current < 5 && (
        <ol className="td-steps" aria-label="Your path to a credit">
          {STEPS.map((label, i) => (
            <li key={label} className={i < current ? 'done' : i === current ? 'now' : undefined} aria-current={i === current ? 'step' : undefined}>
              <span className="mark">{i < current ? <Icon name="check" size={13} /> : i + 1}</span>
              <span>{label}</span>
            </li>
          ))}
        </ol>
      )}

      {now && (
        <div className="td-now">
          <h2>{now[0]}</h2>
          <p>{now[1]}</p>
          {now[2] && <div className="actions">{now[2]}</div>}
        </div>
      )}

      {s && s !== 'verified' && (
        <div className="td-quiet">
          <span>{s === 'rejected' ? 'Clear it from your tables' : 'Your seat opens up for someone else'}</span>
          <ConfirmAction
            label="Leave table" confirm="Leave table" action={leaveTable.bind(null, t.id)}
            title={`Leave ${t.app.name}?`}
            body={s === 'installed' ? 'Your progress so far is lost and you won’t earn the credit.' : 'You can join again later if a seat is free.'}
          />
        </div>
      )}
    </section>
  )
}

function OwnerView({ t }: { t: T }) {
  const count = (s: TesterStatus) => t.members.filter(m => m.status === s).length
  const refund = t.seats - t.members.length // seats nobody ever took
  const active = t.members.filter(m => m.status === 'joined' || m.status === 'installed').length
  return (
    <>
      <div className="td-stats">
        <div><Icon name="phone" size={16} /><b>{count('installed')}</b><span>Testing</span></div>
        <div><Icon name="check" size={16} /><b>{count('verified')}</b><span>Verified</span></div>
        <div><Icon name="users" size={16} /><b>{t.seats - t.filled}</b><span>Open seats</span></div>
      </div>

      <section className="td-card">
        <h2 className="td-title">Tester access</h2>
        <div className="td-access">
          <form action={setTableGroup.bind(null, t.id)} className="opt">
            <strong><Icon name="users" size={16} />Google Group</strong>
            <small>{t.group_email ? 'Add it to your closed test once. Testers join themselves.' : 'Testers let themselves in. Allow anyone to join.'}</small>
            <div className="row">
              <md-outlined-text-field name="group" aria-label="Group email or link" value={t.group_email ?? ''} placeholder="testers@googlegroups.com" />
              <md-filled-tonal-button type="submit">Save</md-filled-tonal-button>
            </div>
          </form>
          <div className="opt">
            <strong><Icon name="globe" size={16} />Emails</strong>
            <small>Paste them into your closed test’s tester list.</small>
            <div className="row"><CopyEmails emails={t.emails} /></div>
          </div>
        </div>
      </section>

      <section className="td-card">
        <h2 className="td-title">Testers <span className="count">{t.members.length}</span></h2>
        {t.members.length ? (
          <ul className="td-people">
            {t.members.map(m => (
              <li key={m.user_id}>
                <Avatar user={{ name: m.profile.display_name, picture: m.profile.avatar_url }} size={32} />
                <div className="grow">
                  <strong>{m.profile.display_name}</strong>
                  <small>{statusHint(m.status, m.streak_start)}</small>
                </div>
                <ProgressRing s={m.status} streak={m.streak_start} size={32} />
                {(m.status === 'joined' || m.status === 'installed') && (
                  <ConfirmAction
                    label="Remove" confirm="Remove tester" action={rejectTester.bind(null, t.id, m.user_id)}
                    title={`Remove ${m.profile.display_name}?`}
                    body="Their seat opens up for someone else. Seats aren’t refunded."
                  />
                )}
              </li>
            ))}
          </ul>
        ) : (
          <p className="muted">No testers yet. Your table is listed under Open tables.</p>
        )}
      </section>

      <div className="td-quiet">
        <span>{refund ? `${refund} unused seat${refund > 1 ? 's' : ''} come${refund > 1 ? '' : 's'} back as credits` : 'All seats were used'}</span>
        <ConfirmAction
          label="Delete table" confirm="Delete table" action={deleteTable.bind(null, t.id)}
          title={`Delete the ${t.app.name} table?`}
          body={`${active ? `${active} tester${active > 1 ? 's are' : ' is'} still testing and will lose their progress. ` : ''}You get ${refund} credit${refund === 1 ? '' : 's'} back for seats nobody took. This can’t be undone.`}
        />
      </div>
    </>
  )
}
