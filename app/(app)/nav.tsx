'use client'
import Link from 'next/link'
import { usePathname } from 'next/navigation'
import { Icon } from '@/app/icons'
import { ChatFab } from './chat'

const links = [
  ['/home', 'Home', 'home'],
  ['/profile', 'My apps', 'apps'],
] as const

// Top tabs on desktop, M3 bottom navigation bar on phones (pure CSS switch).
export default function NavTabs() {
  const path = usePathname()
  return (
    <nav className="tabs" aria-label="Main">
      {links.map(([href, label, icon]) => (
        <Link key={href} href={href} prefetch aria-current={path.startsWith(href) ? 'page' : undefined}>
          <Icon name={icon} />
          <span>{label}</span>
        </Link>
      ))}
    </nav>
  )
}

/** The floating Messages button, bottom right. (New table lives on Home and My apps.) */
export function Fab() {
  return <div className="fabs"><ChatFab /></div>
}
