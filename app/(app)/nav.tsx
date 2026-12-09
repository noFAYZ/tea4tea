'use client'
import Link from 'next/link'
import { usePathname } from 'next/navigation'
import { Icon } from '@/app/icons'

const links = [
  ['/home', 'Home', 'home'],
  ['/profile', 'My apps', 'apps'],
] as const

// Top tabs on desktop, M3 bottom navigation bar on phones (pure CSS switch).
export default function NavTabs() {
  const path = usePathname()
  return (<>
    <nav className="tabs" aria-label="Main">
      {links.map(([href, label, icon]) => (
        <Link key={href} href={href} aria-current={path.startsWith(href) ? 'page' : undefined}>
          <Icon name={icon} />
          <span>{label}</span>
        </Link>
      ))}
    </nav>
    {/* New table, from anywhere in the app (but not on the new-table page itself). */}
    {path !== '/tables/new' && (
      <Link href="/tables/new" className="fab" aria-label="Create a new table">
        <Icon name="plus" size={24} />
        <span>New table</span>
      </Link>
    )}
  </>)
}
