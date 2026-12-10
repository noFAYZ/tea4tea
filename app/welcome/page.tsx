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
        <div className="ob-chips">
          {credits > 0 ? (
            <>
              <span className="ob-chip lime"><Icon name="coin" size={16} />{credits} free credits</span>
              <span className="ob-chip"><Icon name="check" size={16} />Founding member</span>
            </>
          ) : <span className="ob-chip"><Icon name="coin" size={16} />+1 credit per test</span>}
        </div>
        <h1 className="headline">Hi {user.name.split(' ')[0]}, what brings you here?</h1>

        <div className="choices">
          <form action={finishOnboarding.bind(null, 'host')}>
            <button className="choice host">
              {/* 12 seats filling up */}
              <span className="choice-art" aria-hidden="true"><span className="seats-art">{Array.from({ length: 12 }, (_, i) => <i key={i} />)}</span></span>
              <strong>Get testers</strong>
              <small>1 credit per seat</small>
              <span className="choice-go" aria-hidden="true"><Icon name="back" size={18} /></span>
            </button>
          </form>
          <form action={finishOnboarding.bind(null, 'test')}>
            <button className="choice test">
              {/* 14 days ticking by, a credit at the end */}
              <span className="choice-art" aria-hidden="true"><span className="days-art">{Array.from({ length: 14 }, (_, i) => <i key={i} />)}<b><Icon name="coin" size={18} /></b></span></span>
              <strong>Test apps</strong>
              <small>+1 credit per test</small>
              <span className="choice-go" aria-hidden="true"><Icon name="back" size={18} /></span>
            </button>
          </form>
        </div>

        {first && (
          <form action={startWithTea4tea.bind(null, first.id)} className="first-test">
            <span className="first-tag">Start here</span>
            <AppIcon app={first.app} size={44} />
            <strong>Test tea4tea</strong>
            <span className="first-plus">+1</span>
            <md-filled-tonal-button type="submit">Join</md-filled-tonal-button>
          </form>
        )}
      </main>
    </>
  )
}
