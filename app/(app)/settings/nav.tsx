'use client'
import { useEffect, useRef, useState } from 'react'
import { Icon, type IconName } from '@/app/icons'
import { PlatformLogo } from '../ui'

const SECTIONS: [id: string, label: string, icon: IconName][] = [
  ['profile', 'Profile', 'profile'],
  ['stats', 'Your stats', 'chart'],
  ['appearance', 'Appearance', 'sun'],
  ['testing', 'Testing', 'phone'],
  ['play', 'Google Play', 'external'],
  ['account', 'Account', 'shield'],
]

/** Left menu as tabs: the URL hash picks the section (CSS :target shows it), so links like /settings#testing work. */
export default function SettingsNav() {
  const [active, setActive] = useState('profile')
  const nav = useRef<HTMLElement>(null)
  // On phones the menu is a sideways chip bar: keep the current chip in view.
  useEffect(() => {
    const el = nav.current?.querySelector<HTMLElement>('[aria-current]')
    if (el && nav.current) nav.current.scrollLeft = el.offsetLeft - nav.current.offsetLeft - 16
  }, [active])
  useEffect(() => {
    const sync = () => setActive(SECTIONS.some(([id]) => `#${id}` === location.hash) ? location.hash.slice(1) : 'profile')
    sync()
    addEventListener('hashchange', sync)
    return () => removeEventListener('hashchange', sync)
  }, [])
  return (
    <nav ref={nav} aria-label="Settings sections">
      {SECTIONS.map(([id, label, icon]) => (
        <a key={id} href={`#${id}`} aria-current={active === id ? 'page' : undefined}>
          {id === 'play' ? <PlatformLogo id="android" size={20} /> : <Icon name={icon} size={20} />}
          <span>{label}</span>
        </a>
      ))}
    </nav>
  )
}
