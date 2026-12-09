import { redirect } from 'next/navigation'
import { getUser } from '@/utils/supabase/server'
import Brand from '@/app/brand'
import { Icon } from '@/app/icons'
import { finishOnboarding } from '../(app)/actions'
import { getProfile } from '../(app)/queries'

export const metadata = { title: 'Welcome · tea4tea' }

// Shown once (profiles.onboarded_at is null); the (app) layout sends new users here.
export default async function Welcome() {
  const user = await getUser()
  if (!user) redirect('/login')
  const { credits, onboarded_at } = await getProfile()
  if (onboarded_at) redirect('/home')

  return (
    <>
      <header className="nav"><Brand href="/welcome" /></header>
      <main className="onboard">
        <p className="eyebrow">Welcome, {user.name.split(' ')[0]}</p>
        <h1 className="headline">What brings you to the table?</h1>
        <p className="muted">You start with <b>{credits} credits</b>. Pick one to begin, you can always do both.</p>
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
