import { redirect } from 'next/navigation'
import { getUser } from '@/utils/supabase/server'
import Brand from '@/app/brand'
import CreditsMenu from './credits-menu'
import UserMenu from '@/app/user-menu'
import NavTabs, { Fab } from './nav'
import { getProfile } from './queries'

export default async function AppLayout({ children }: { children: React.ReactNode }) {
  const user = await getUser()
  if (!user) redirect('/login')
  const { credits, onboarded_at } = await getProfile()
  if (!onboarded_at) redirect('/welcome')
  return (
    <>
      <header className="nav app-nav">
        <Brand href="/home" />
        <NavTabs />
        <CreditsMenu credits={credits} />
        <UserMenu user={user} />
      </header>
      {children}
      <Fab />
    </>
  )
}
