'use client'
import { useActionState, useState } from 'react'
import { changePassword, setTheme, updateProfile } from '@/app/actions'
import { setPlayEmail } from '../actions'

function Note({ state }: { state: { error?: string; message?: string } | null }) {
  if (state?.error) return <p className="note error" role="alert">{state.error}</p>
  if (state?.message) return <p className="note success" role="status">{state.message}</p>
  return null
}

export function ProfileForm({ name }: { name: string }) {
  const [state, action, pending] = useActionState(updateProfile, null)
  return (
    <form action={action} className="fields grow">
      {/* inputmode/type/autocomplete spelled out: the element reflects them onto itself, and SSR must match */}
      <md-outlined-text-field inputmode="" type="text" label="Display name" name="name" value={name} required maxlength={60} autocomplete="name" />
      <Note state={state} />
      <div className="row-end">
        <md-filled-button type="submit" disabled={pending}>{pending ? 'Saving…' : 'Save'}</md-filled-button>
      </div>
    </form>
  )
}

export function PlayEmailForm({ value }: { value: string }) {
  const [state, action, pending] = useActionState(setPlayEmail, null)
  return (
    <form action={action} className="fields">
      <md-outlined-text-field inputmode=""
        label="Google Play email" name="play_email" type="email" value={value} autocomplete="email"
        supporting-text="The Google account on your phone's Play Store. Leave empty to use your sign-in email."
      />
      <Note state={state} />
      <div className="row-end">
        <md-filled-tonal-button type="submit" disabled={pending}>{pending ? 'Saving…' : 'Save'}</md-filled-tonal-button>
      </div>
    </form>
  )
}

export function PasswordForm() {
  const [state, action, pending] = useActionState(changePassword, null)
  return (
    <form action={action} className="fields">
      <md-outlined-text-field inputmode="" label="New password" name="password" type="password" required minlength={8} autocomplete="new-password" supporting-text="At least 8 characters" />
      <md-outlined-text-field inputmode="" label="Confirm new password" name="confirm" type="password" required autocomplete="new-password" />
      <Note state={state} />
      <div className="row-end">
        <md-filled-tonal-button type="submit" disabled={pending}>{pending ? 'Updating…' : 'Update password'}</md-filled-tonal-button>
      </div>
    </form>
  )
}

const themes = [
  ['system', 'System'],
  ['light', 'Light'],
  ['dark', 'Dark'],
] as const

// ponytail: native radios styled as tiles; md-radio's change event doesn't map cleanly onto React 19 props.
export function ThemePicker({ current }: { current: string }) {
  const [theme, set] = useState(current)
  function pick(t: string) {
    set(t)
    // Instant; the cookie keeps it on reload.
    if (t === 'system') delete document.documentElement.dataset.theme
    else document.documentElement.dataset.theme = t
    setTheme(t)
  }
  return (
    <div className="theme-grid" role="radiogroup" aria-label="Theme">
      {themes.map(([value, label]) => (
        <label key={value} className="theme-tile">
          <span className={`swatch ${value}`} aria-hidden="true"><i /><i /><i /></span>
          <span className="theme-label">
            <input type="radio" name="theme" value={value} checked={theme === value} onChange={() => pick(value)} />
            {label}
          </span>
        </label>
      ))}
    </div>
  )
}
