import { redirect } from 'next/navigation'
import { getUser } from '@/utils/supabase/server'
import Brand from '@/app/brand'
import CreditsMenu from './credits-menu'
import UserMenu from '@/app/user-menu'
import NavTabs, { Fab } from './nav'
import { ChatDock } from './chat'
import { getProfile, getUnreadCount } from './queries'

export default async function AppLayout({ children, modal }: { children: React.ReactNode; modal: React.ReactNode }) {
  const user = await getUser()
  if (!user) redirect('/login')
  const [{ credits, onboarded_at }, unread] = await Promise.all([getProfile(), getUnreadCount()])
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
      {modal}
      <Fab />
      <ChatDock me={user.id} unread={unread} />
    </>
  )
}
