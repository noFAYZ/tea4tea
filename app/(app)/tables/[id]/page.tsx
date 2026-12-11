import Link from 'next/link'
import { notFound, redirect } from 'next/navigation'
import ShareButton from '@/app/share-button'
import { Avatar } from '@/app/brand'
import { Icon, type IconName } from '@/app/icons'
import { claimCredit, deleteTable, joinTable, leaveTable, refreshTable, rejectTester, setStep, setTableGroup } from '../../actions'
import { ConfirmAction } from '../../dialogs'
import GetApp from '../../link-phone'
import { getDevices, getPlayEmail, getTable, groupUrl, listingUrl, testingUrl, type TesterStatus } from '../../queries'
import { AppIcon, Category, Note, ProgressRing, Tip, VERIFY_DAYS, daysSince, shortDate, statusHint, testDays } from '../../ui'
import { ChatButton } from '../../chat'
import CopyEmails from './copy-emails'
import GroupField from './group-field'

type T = NonNullable<Awaited<ReturnType<typeof getTable>>>
const PLAY = '/google-play-icon.svg', GROUPS = '/google-groups-icon.png'

// Two columns on wide screens: the app and the people on the left, your progress (or the host's numbers) on the right,
// sticky. On phones the right column comes straight after the app, so the next step is never far down.
export default async function TableDetail({ params, searchParams }: {
  params: Promise<{ id: string }>
  searchParams: Promise<{ error?: string }>
}) {
  const [{ id }, { error }] = await Promise.all([params, searchParams])
  // Preload: Tracker needs these for testers; starting them now overlaps them with getTable instead of after it.
  void getDevices(); void getPlayEmail()
  const t = await getTable(id)
  if (!t) notFound()
  if (t.slug !== id) redirect(`/tables/${t.slug}`) // old /tables/<uuid> links

  return (
    <main className="page td">
      <Link href={t.mine ? '/profile?tab=hosting' : t.myStatus ? '/home?tab=joined' : '/home'} className="back">
        <span><Icon name="back" size={18} /></span>{t.mine ? 'Hosting' : t.myStatus ? 'Joined' : 'Tables'}
      </Link>
      <Note error={error} />
      <div className="td-grid">
        <AppHead t={t} />
        <Hero t={t} />
        <aside className="td-side">{t.mine ? <HostNumbers t={t} /> : <><Tracker t={t} /><HostCard t={t} /></>}</aside>
        {t.mine && <div className="td-rest"><HostPeople t={t} /></div>}
      </div>
    </main>
  )
}

/** Full-width app header above both columns. */
function AppHead({ t }: { t: T }) {
  return (
    <header className="td-head td-id">
      <AppIcon app={t.app} size={72} />
      <div className="td-name">
        <Category id={t.app.category} />
        <h1>{t.app.name}</h1>
      </div>
      <div className="td-links">
      {/*   <a className="td-store" href={listingUrl(t.app.package_name)} target="_blank" rel="noreferrer">
          <img src={PLAY} alt="" width={16} height={16} />Google Play<Icon name="external" size={13} />
        </a> */}
        <ShareButton slug={t.slug} title={t.app.name} />
      </div>
    </header>
  )
}

function Hero({ t }: { t: T }) {
  const age = daysSince(t.created_at)
  return (
    <section className="td-hero">
 

<ul className="td-facts">
  <li title={`Opened ${shortDate(t.created_at)}`}>
   <Icon name="calendar" size={20} />
    <span className="td-fact-content">
      <b>{age === 0 ? 'Today' : `${age}d ago`}</b>
      
    </span>
  </li>

  <li>
    <Icon name="clock" size={20} />
    <span className="td-fact-content">
      <b>{VERIFY_DAYS} days</b>
 
    </span>
  </li>

  {!t.mine && (
    <li className="is-reward">
     <Icon name="coin" size={20} />
      <span className="td-fact-content">
        <b>1</b>
       
      </span>
    </li>
  )}
</ul>

      {t.notes && (
        <blockquote className="td-note">
          <span>{t.mine ? 'Your note' : 'Note from the host'}</span>
          <p>{t.notes}</p>
        </blockquote>
      )}
      {t.app.description && (
        <div className="td-about">
          <h2>About {t.app.name}</h2>
          <p>{t.app.description}</p>
          {/* Clamped to 4 lines; opening this shows the rest (globals.css). */}
          {t.app.description.length > 240 && <details><summary><span>Read more</span><span>Show less</span></summary></details>}
        </div>
      )}
    </section>
  )
}

function ExternalButton({ href, children, logo }: { href: string; children: React.ReactNode; logo?: string }) {
  return (
    <md-outlined-button href={href} target="_blank" has-icon trailing-icon>
      {logo && <img className="btn-logo" src={logo} alt="" width={18} height={18} />}{children}<Icon slot="icon" name="external" size={18} />
    </md-outlined-button>
  )
}

// ── Tester: vertical tracker. Same four steps as the Android app (ui/TableDetail.kt). Explanations live in tips. ──
type Sub = { step: 'group' | 'optin' | 'install'; button: string; doneLabel: string; tip: string; href: string; logo: string; done: boolean; locked?: boolean }

async function Tracker({ t }: { t: T }) {
  const full = t.filled >= t.seats
  const s = t.myStatus
  const [devices, playEmail] = s ? await Promise.all([getDevices(), getPlayEmail()]) : [[], '']
  const claimable = s === 'installed' && daysSince(t.myStreak) >= VERIFY_DAYS
  // 0 join · 1 get access · 2 keep it 14 days · 3 claim · 4 all done · -1 removed
  const current = !s ? 0 : s === 'rejected' ? -1 : s === 'verified' ? 4 : claimable ? 3 : s === 'installed' ? 2 : 1
  const days = s ? testDays(s, t.myStreak) : 0

  // Installed means access worked, so group and opt-in count as done (and stay ticked).
  const got = s === 'installed' || s === 'verified'
  const byPhone = got && !!t.myLastSeen
  const subs: Sub[] = [
    ...(t.group_email ? [{ step: 'group', button: 'Join group', doneLabel: 'Joined the group', tip: 'Join with the Google account you use on Google Play.',
      href: groupUrl(t.group_email), logo: GROUPS, done: t.myGroup || got, locked: got } as Sub] : []),
    { step: 'optin', button: 'Test opt-in', doneLabel: 'Opted in', href: testingUrl(t.app.package_name), logo: PLAY, done: t.myOptin || got, locked: got,
      tip: t.group_email ? 'Tap “Become a tester” on the opt-in page.'
        : `The host adds ${playEmail} to the tester list, then you tap “Become a tester”. Another Google account? Change it in Settings.` },
    { step: 'install', button: 'Install', doneLabel: byPhone ? 'Installed · confirmed by your phone' : 'Installed', href: listingUrl(t.app.package_name), logo: PLAY,
      done: got, locked: byPhone, tip: byPhone ? 'Your phone confirmed the install.' : `Tick it once it’s installed: that starts your ${VERIFY_DAYS} days.` },
  ]

  const subList = (
    <ol className={`td-sub${current > 1 ? ' compact' : ''}`} aria-label="Get access">
      {subs.map(x => (
        <li key={x.step} className={x.done ? 'done' : undefined}>
          <form action={setStep.bind(null, t.id, x.step, !x.done)}>
            <button type="submit" className="tick" disabled={x.locked} aria-pressed={x.done}
              aria-label={`${x.button}: ${x.locked ? 'done' : x.done ? 'done, tap to undo' : 'mark as done'}`}>
              {x.done && <Icon name="check" size={13} />}
            </button>
          </form>
          {current > 1 || x.locked
            ? <span className="label">{x.doneLabel}</span>
            : <ExternalButton href={x.href} logo={x.logo}>{x.button}</ExternalButton>}
          {current <= 1 && <Tip text={x.tip} />}
        </li>
      ))}
    </ol>
  )
  const phone = devices.length
    ? <div className="td-phone"><form action={refreshTable.bind(null, t.id)}><md-text-button type="submit">Check now</md-text-button></form>
        <Tip text="Your phone checks the install whenever you open tea4tea on it, and twice a day." /></div>
    : current === 1 && <div className="td-phone"><GetApp /><Tip text="Optional. The Android app confirms your install by itself." /></div>

  const steps: { title: string; tip?: string; body?: React.ReactNode }[] = [
    { title: 'Join the table', tip: 'Seats are first come, first served.',
      body: full ? <p className="td-muted">This table is full.</p> : <form action={joinTable.bind(null, t.id)}><md-filled-button type="submit" class="wide">Join table</md-filled-button></form> },
    { title: 'Get access', tip: 'Do these in order. Tick each one when it’s done.', body: <>{subList}{phone}</> },
    { title: `Keep it ${VERIFY_DAYS} days`, tip: byPhone ? 'Keep it installed. More than 2 days without a phone check restarts the count.' : 'Keep it installed and open it now and then.', body: phone || undefined },
    { title: 'Claim your credit', body: <form action={claimCredit.bind(null, t.id)}><md-filled-button type="submit" class="wide">Claim 1 credit</md-filled-button></form> },
  ]

  return (
    <section className="td-track" aria-label="Your progress">
      {current === 0 ? (
        <header className="td-track-head">
          <span className="td-reward"><Icon name="coin" size={22} /></span>
          <div><strong>Earn 1 credit</strong><small>{VERIFY_DAYS} days of testing</small></div>
        </header>
      ) : s && (
        <header className="td-track-head">
          <ProgressRing s={s} streak={t.myStreak} size={52} />
          <div>
            <strong>{s === 'verified' ? 'Verified' : s === 'rejected' ? 'Removed' : claimable ? 'All done' : s === 'installed' ? `${VERIFY_DAYS - days} days to go` : 'Getting access'}</strong>
            <small>{s === 'verified' ? '+1 credit earned' : s === 'rejected' ? 'The host removed you' : claimable ? 'Claim your credit' : s === 'installed' ? `Day ${days + 1} of ${VERIFY_DAYS}` : 'Your days start at install'}</small>
            {(s === 'installed' || s === 'verified') && (
              <div className="segs" aria-hidden="true">
                {Array.from({ length: VERIFY_DAYS }, (_, i) => <i key={i} className={i < days || s === 'verified' || claimable ? 'on' : undefined} />)}
              </div>
            )}
          </div>
        </header>
      )}

      {current >= 0 && (
        <ol className="vsteps">
          {steps.map((st, i) => {
            const state = i < current ? 'done' : i === current ? 'now' : 'todo'
            return (
              <li key={st.title} className={state} aria-current={state === 'now' ? 'step' : undefined}>
                <span className="mark">{state === 'done' ? <Icon name="check" size={14} /> : i + 1}</span>
                <div className="vstep-body">
                  <span className="vstep-title"><strong>{st.title}</strong>{state === 'now' && st.tip && <Tip text={st.tip} />}</span>
                  {state === 'now' && st.body}
                  {i === 1 && state === 'done' && subList}
                </div>
              </li>
            )
          })}
        </ol>
      )}

      {s && s !== 'verified' && (
        <footer className="td-foot">
          <ConfirmAction
            label="Leave table" confirm="Leave table" action={leaveTable.bind(null, t.id)}
            title={`Leave ${t.app.name}?`}
            body={s === 'installed' ? 'Your progress so far is lost and you won’t earn the credit.' : 'Your seat goes to someone else. You can join again later if a seat is free.'}
          />
        </footer>
      )}
    </section>
  )
}

function HostCard({ t }: { t: T }) {
  return (
    <section className="td-card td-host">
      <Avatar user={{ name: t.owner.display_name, picture: t.owner.avatar_url ?? '' }} size={44} />
      <div className="grow">
        <small>Host</small>
        <strong>{t.owner.display_name}</strong>
      </div>
      {t.myStatus ? <ChatButton to={t.owner_id} name={t.owner.display_name} /> : <Tip text="Join the table to message the host." />}
    </section>
  )
}

// ── Host ──
function HostNumbers({ t }: { t: T }) {
  const count = (s: TesterStatus) => t.members.filter(m => m.status === s).length
  const refund = t.seats - t.members.length // seats nobody ever took
  const active = t.members.filter(m => m.status === 'joined' || m.status === 'installed').length
  const open = t.seats - t.filled
  const stats: [IconName, number, string][] = [['users', count('joined'), 'Getting access'], ['phone', count('installed'), 'Testing'], ['check', count('verified'), 'Verified']]
  return (
    <section className="td-track" aria-label="Your table">
      <header className="td-track-head">
        <span className="td-seats" style={{ '--p': t.filled / t.seats } as React.CSSProperties}><span><b>{t.filled}</b>/{t.seats}</span></span>
        <div>
          <span className="vstep-title"><strong>{open ? `${open} open seat${open > 1 ? 's' : ''}` : 'Full'}</strong><Tip text="Your table is listed under Open tables while seats are free." /></span>
          <small>{t.members.length} tester{t.members.length === 1 ? '' : 's'} so far</small>
        </div>
      </header>
      <ul className="td-stats">
        {stats.map(([icon, n, label]) => <li key={label}><Icon name={icon} size={18} /><span>{label}</span><b>{n}</b></li>)}
      </ul>
      <footer className="td-foot">
        <ConfirmAction
          label="Delete table" confirm="Delete table" action={deleteTable.bind(null, t.id)}
          title={`Delete the ${t.app.name} table?`}
          body={`${active ? `${active} tester${active > 1 ? 's are' : ' is'} still testing and will lose their progress. ` : ''}You get ${refund} credit${refund === 1 ? '' : 's'} back for seats nobody took. This can’t be undone.`}
        />
      </footer>
    </section>
  )
}

function HostPeople({ t }: { t: T }) {
  return (
    <>
      <section className="td-card-h">
        <h2 className="td-title">Tester access</h2>
        <div className="td-access">
          <div className="opt">
            <span className="vstep-title"><strong><img src={GROUPS} alt="" width={18} height={18} />Google Group</strong>
              <Tip text="Add the group to your closed test once. Testers join it themselves, so let anyone join." /></span>
            <GroupField group={t.group_email} href={t.group_email ? groupUrl(t.group_email) : null} action={setTableGroup.bind(null, t.id)} />
          </div>
        </div>
      </section>

      <section className="td-card-h">
        <div className="td-card-head">
          <h2 className="td-title">Testers <span className="count">{t.members.length}</span></h2>
          <span className="vstep-title"><CopyEmails emails={t.emails} /><Tip text="Paste these into your closed test’s tester list in Play Console (not needed for testers in your Google Group)." /></span>
        </div>
        {t.members.length ? (
          <ul className="td-people">
            {t.members.map(m => (
              <li key={m.user_id}>
                <Avatar user={{ name: m.profile.display_name, picture: m.profile.avatar_url }} size={36} />
                <div className="grow">
                  <span className="td-who">
                    <strong>{m.profile.display_name}</strong>
                    {(m.status === 'installed' || m.status === 'verified') && (m.last_seen
                      ? <span className="vchip auto" title="Its phone confirms the install"><Icon name="phone" size={13} />Phone-verified</span>
                      : <span className="vchip self" title="The tester ticked “installed” themselves; no phone confirms it"><Icon name="info" size={13} />Self-reported</span>)}
                  </span>
                  <small>{statusHint(m.status, m.streak_start, m)}</small>
                </div>
                <ProgressRing s={m.status} streak={m.streak_start} size={34} />
                <ChatButton compact to={m.user_id} name={m.profile.display_name} />
                {(m.status === 'joined' || m.status === 'installed') && (
                  <ConfirmAction
                    icon="trash" label={`Remove ${m.profile.display_name}`} confirm="Remove tester" action={rejectTester.bind(null, t.id, m.user_id)}
                    title={`Remove ${m.profile.display_name}?`}
                    body="Their seat opens up for someone else. Seats aren’t refunded."
                  />
                )}
              </li>
            ))}
          </ul>
        ) : (
          <p className="muted">No testers yet.</p>
        )}
      </section>
    </>
  )
}
