import { redirect } from 'next/navigation'
import { getUser } from '@/utils/supabase/server'
import Brand from '@/app/brand'
import { Icon } from '@/app/icons'
import { finishOnboarding, startWithTea4tea } from '../(app)/actions'
import { getProfile, getTea4teaTable } from '../(app)/queries'
import { AppIcon } from '../(app)/ui'

export const metadata = { title: 'Welcome · tea4tea' }

// Shown once (profiles.onboarded_at is null); the (app) layout sends new users here.
export default async function Welcome() {
  const user = await getUser()
  if (!user) redirect('/login')
  const [{ credits, onboarded_at }, first] = await Promise.all([getProfile(), getTea4teaTable()])
  if (onboarded_at) redirect('/home')

  return (
    <>
      <header className="nav"><Brand href="/welcome" /></header>
      <main className="onboard">
        <p className="eyebrow">Welcome, {user.name.split(' ')[0]}</p>
        <h1 className="headline">What brings you to the table?</h1>
        <p className="muted">You start with <b>{credits} credits</b>. Pick one to begin, you can always do both.</p>
        {first && (
          <form action={startWithTea4tea.bind(null, first.id)} className="first-test">
            <AppIcon app={first.app} size={56} />
            <div>
              <strong>Start by testing tea4tea</strong>
              <span>Opt in, install, keep it 14 days · +1 credit</span>
            </div>
            <md-filled-button type="submit">Join</md-filled-button>
          </form>
        )}
        <div className="choices">
          <form action={finishOnboarding.bind(null, 'host')}>
            <button className="choice">
              <span className="choice-icon"><Icon name="tables" size={28} /></span>
              <strong>Get testers for my app</strong>
              <span>Connect Google Play, add your apps and open a table. 1 credit per seat.</span>
            </button>
          </form>
          <form action={finishOnboarding.bind(null, 'test')}>
            <button className="choice">
              <span className="choice-icon"><Icon name="phone" size={28} /></span>
              <strong>Test apps & earn credits</strong>
              <span>Join a table and keep the app installed for 14 days. +1 credit per verified test.</span>
            </button>
          </form>
        </div>
      </main>
    </>
  )
}
