import { redirect } from 'next/navigation'
import { getUser } from '@/utils/supabase/server'
import Brand from '@/app/brand'
import CreditsMenu from './credits-menu'
import UserMenu from '@/app/user-menu'
import NavTabs, { Fab } from './nav'
import { ChatDock } from './chat'
import { HostDialog } from './host'
import { getProfile, getUnreadCount } from './queries'

export default async function AppLayout({ children }: { children: React.ReactNode }) {
  const user = await getUser()
  if (!user) redirect('/login')
  const [{ credits, pending, onboarded_at }, unread] = await Promise.all([getProfile(), getUnreadCount()])
  if (!onboarded_at) redirect('/welcome')
  return (
    <>
      <header className="nav app-nav">
        <Brand href="/home" />
        <NavTabs />
        <CreditsMenu credits={credits} pending={pending} />
        <UserMenu user={user} />
      </header>
      {children}
      <HostDialog />
      <Fab />
      <ChatDock me={user.id} unread={unread} />
    </>
  )
}
