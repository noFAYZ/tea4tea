import { cookies } from 'next/headers'
import { redirect } from 'next/navigation'
import { getUser } from '@/utils/supabase/server'
import { deleteMyAccount, signOut } from '@/app/actions'
import { Avatar } from '@/app/brand'
import { getConnection } from '@/utils/play'
import { Icon, type IconName } from '@/app/icons'
import { disconnectPlay, unlinkDevice } from '../actions'
import { ConfirmAction } from '../dialogs'
import GetApp from '../link-phone'
import { IMPORT_HREF, PlayInfo } from '../play'
import { getDevices, getPlayEmail } from '../queries'
import { Note, PlatformLogo, shortDate } from '../ui'
import { PasswordForm, PlayEmailForm, ProfileForm, ThemePicker } from './forms'
import SettingsNav from './nav'
import YourStats from './stats'
import { Suspense } from 'react'

export const metadata = { title: 'Settings · tea4tea' }

function Section({ id, icon, logo, title, desc, children }: {
  id: string; icon?: IconName; logo?: boolean; title: React.ReactNode; desc: React.ReactNode; children: React.ReactNode
}) {
  return (
    <section className="panel setting-section" id={id}>
      <header className="setting-head">
        <span className="section-icon">{logo ? <PlatformLogo id="android" size={22} /> : <Icon name={icon!} size={22} />}</span>
        <div>
          <h2>{title}</h2>
          <p className="muted">{desc}</p>
        </div>
      </header>
      {children}
    </section>
  )
}

export default async function Settings({ searchParams }: { searchParams: Promise<{ error?: string }> }) {
  const user = await getUser()
  if (!user) redirect('/login')
  const [{ error }, play, devices, playEmail] = await Promise.all([searchParams, getConnection(user.id), getDevices(), getPlayEmail()])
  const theme = (await cookies()).get('theme')?.value ?? 'system'
  const isGoogle = user.provider === 'google'

  return (
    <main className="settings">
      <aside className="settings-nav">
        <div className="me">
          <Avatar user={user} size={44} />
          <div><strong>{user.name}</strong><small>{user.email}</small></div>
        </div>
        <SettingsNav />
      </aside>

      <div className="settings-body">
        <header className="settings-head">
          <p className="eyebrow">Your account</p>
          <h1 className="headline">Settings</h1>
        </header>
        <Note error={error} />

        <Section id="profile" icon="profile" title="Profile" desc="How you show up around the table.">
          <div className="profile">
            <Avatar user={user} size={72} />
            <ProfileForm name={user.name} />
          </div>
        </Section>

        <Section id="stats" icon="chart" title="Your stats" desc="Credits, tests and tables at a glance.">
          <Suspense fallback={<div className="skel" style={{ height: 320, borderRadius: 20 }} />}><YourStats /></Suspense>
        </Section>

        <Section id="appearance" icon="sun" title="Appearance" desc="Pick a brew. System follows your device.">
          <ThemePicker current={theme} />
        </Section>

        <Section id="testing" icon="phone" title="Testing" desc="How hosts add you, and the phones that confirm your tests.">
          <PlayEmailForm value={playEmail === user.email ? '' : playEmail} />
          <div className="setting-list">
            {devices.map(d => (
              <div key={d.id} className="setting-row">
                <span className="row-icon"><Icon name="phone" size={20} /></span>
                <div className="grow">
                  <strong>{d.name || 'Android phone'}</strong>
                  <small>{d.last_seen ? `Verifying · last check-in ${shortDate(d.last_seen)}` : 'Linked · not checked in yet'}</small>
                </div>
                <ConfirmAction
                  label="Unlink" confirm="Unlink phone" action={unlinkDevice.bind(null, d.id)}
                  title="Unlink this phone?"
                  body="It stops confirming your tests. Days count only while a linked phone checks in."
                />
              </div>
            ))}
            <div className="setting-row">
              <span className="row-icon"><Icon name="android" size={20} /></span>
              <div className="grow">
                <strong>{devices.length ? 'Add another phone' : 'No phone verifying yet'}</strong>
                <small>Sign in to the tea4tea Android app; it confirms your installs by itself.</small>
              </div>
              <GetApp />
            </div>
          </div>
        </Section>

        <Section id="play" logo title={<span className="with-info">Google Play Console <PlayInfo /></span>} desc="Connect once to import apps with their store title, description and icon.">
          <div className="setting-list">
            <div className="setting-row">
              <span className={`status-dot${play ? ' on' : ''}`} aria-hidden="true" />
              <div className="grow">
                <strong>{play ? play.google_email : 'Not connected'}</strong>
                <small>{play ? `Connected since ${shortDate(play.created_at)}` : 'Signing in with Google connects it. Or connect another Google account that can see your apps.'}</small>
              </div>
              {play ? (
                <div className="row">
                  <ConfirmAction
                    label="Disconnect" confirm="Disconnect" action={disconnectPlay}
                    title="Disconnect Google Play?"
                    body="Your imported apps and tables stay. You’ll need to connect again to add or update apps."
                  />
                  <md-filled-tonal-button href={IMPORT_HREF}>Add apps</md-filled-tonal-button>
                </div>
              ) : (
                <md-filled-button href="/api/play?next=%2Fsettings%23play">Connect</md-filled-button>
              )}
            </div>
          </div>
        </Section>

        <Section id="account" icon="shield" title="Account" desc={<>Sign-in details and session · <a href="/privacy">Privacy</a> · <a href="/terms">Terms</a></>}>
          <div className="setting-list">
            <div className="setting-row">
              <div className="grow"><strong>Email</strong><small>{user.email}</small></div>
            </div>
            <div className="setting-row">
              <div className="grow"><strong>Signed in with</strong><small>{isGoogle ? 'Google' : 'Email & password'}</small></div>
            </div>
          </div>
          {!isGoogle && (
            <details className="disclosure">
              <summary>Change password</summary>
              <PasswordForm />
            </details>
          )}
          <div className="setting-row danger">
            <span className="row-icon"><Icon name="logout" size={20} /></span>
            <div className="grow"><strong>Sign out</strong><small>End your session on this browser.</small></div>
            <form action={signOut}><md-outlined-button type="submit">Sign out</md-outlined-button></form>
          </div>
          <div className="setting-row danger">
            <span className="row-icon"><Icon name="close" size={20} /></span>
            <div className="grow"><strong>Delete account</strong><small>Removes your account, apps, tables and credits for good.</small></div>
            <ConfirmAction
              label="Delete" confirm="Delete my account" action={deleteMyAccount}
              title="Delete your account?"
              body="Your profile, apps, hosted tables, tests and credits are erased, testers at your tables lose their progress, and Google Play access is revoked. This can’t be undone."
            />
          </div>
        </Section>
      </div>
    </main>
  )
}
