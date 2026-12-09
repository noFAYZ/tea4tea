'use client'
import { useRef } from 'react'
import { signOut } from './actions'
import { Avatar } from './brand'
import { Icon } from './icons'
import type { User } from '../utils/supabase/server'

export default function UserMenu({ user }: { user: User }) {
  const menu = useRef<HTMLElement & { open: boolean }>(null)
  return (
    <span className="user-menu">
      <button
        id="user-menu-anchor" className="avatar-btn" aria-haspopup="menu" aria-label="Account menu"
        onClick={() => { menu.current!.open = !menu.current!.open }}
      >
        <Avatar user={user} />
      </button>
      <md-menu
        ref={menu} anchor="user-menu-anchor" positioning="popover"
        anchor-corner="end-end" menu-corner="start-end" y-offset={8}
      >
        <div className="menu-head">
          <Avatar user={user} size={44} />
          <div>
            <strong>{user.name}</strong>
            <span>{user.email}</span>
          </div>
        </div>
        <md-divider role="separator" tabindex="-1" />
        <md-menu-item href="/profile">
          <Icon slot="start" name="apps" />
          <div slot="headline">My apps</div>
        </md-menu-item>
        <md-menu-item href="/settings">
          <Icon slot="start" name="settings" />
          <div slot="headline">Settings</div>
        </md-menu-item>
        <md-divider role="separator" tabindex="-1" />
        <md-menu-item onClick={() => signOut()}>
          <Icon slot="start" name="logout" />
          <div slot="headline">Sign out</div>
        </md-menu-item>
      </md-menu>
    </span>
  )
}
