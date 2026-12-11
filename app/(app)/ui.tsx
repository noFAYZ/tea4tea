import Link from 'next/link'
import { Icon, type IconName } from '@/app/icons'
import { categoryLabel } from '@/utils/categories'
import type { AppInfo, Table, TesterStatus } from './queries'

const colors = ['#8b4a1f', '#386663', '#4c662b', '#904a47', '#6750a4', '#0b6e99', '#5c4132']
const colorFor = (s: string) => colors[[...s].reduce((h, c) => (h * 31 + c.charCodeAt(0)) >>> 0, 7) % colors.length]
export const shortDate = (iso: string) => new Date(iso).toLocaleDateString('en', { month: 'short', day: 'numeric' })


/** Platforms a table can target; logos are the files in /public. Only Android is live so far. */
export const PLATFORMS = [
  { id: 'android', label: 'Android', store: 'Google Play', logo: '/google-play-icon.svg', color: 'light-dark(#01875f, #3ddc84)', live: true },
  { id: 'ios', label: 'iOS', store: 'App Store', logo: '/apple-app-store.svg', color: 'light-dark(#1a74e8, #4fa3ff)', live: false },
  { id: 'windows', label: 'Windows', store: 'Microsoft Store', logo: '/microsoft-windows-icon.svg', color: 'light-dark(#0078d4, #4cc2ff)', live: false },
  { id: 'macos', label: 'macOS', store: 'Mac App Store', logo: '/macOS-icon.svg', color: 'light-dark(#1d1d1f, #e5e5ea)', live: false },
  { id: 'linux', label: 'Linux', store: 'Linux', logo: '/linux-tux.svg', color: 'light-dark(#c58b00, #f5bd0c)', live: false },
] as const
export type PlatformId = (typeof PLATFORMS)[number]['id']

export function PlatformLogo({ id, size = 24 }: { id: PlatformId; size?: number }) {
  const p = PLATFORMS.find(p => p.id === id)!
  return <img className="platform-logo" src={p.logo} alt={p.label} width={size} height={size} />
}

/** Store icon (or a coloured letter tile) with the platform badge on its corner. Every app is Android for now. */
export function AppIcon({ app, size = 48, platform = 'android' }: { app: AppInfo; size?: number; platform?: PlatformId }) {
  const badge = Math.max(16, Math.round(size * 0.36))
  const p = PLATFORMS.find(p => p.id === platform)!
  return (
    <span className="app-icon-wrap" style={{ width: size, height: size, '--platform': p.color } as React.CSSProperties}>
      {app.icon_url
        ? <img className="app-icon" src={app.icon_url} alt="" width={size} height={size} referrerPolicy="no-referrer" />
        : <span className="app-icon" style={{ background: colorFor(app.package_name), width: size, height: size, fontSize: size * 0.44 }} aria-hidden="true">
            {app.name[0]?.toUpperCase()}
          </span>}
      <span className="platform-badge" style={{ width: badge, height: badge }} title={`${p.label} · ${p.store}`}>
        <PlatformLogo id={platform} size={Math.round(badge * 0.6)} />
      </span>
    </span>
  )
}

/** Small overline above an app name: "Tools", "Games · Puzzle". */
export function Category({ id }: { id?: string | null }) {
  if (!id) return null
  return <span className="overline">{id.startsWith('GAME_') ? `Games · ${categoryLabel(id)}` : categoryLabel(id)}</span>
}

type Tone = 'neutral' | 'primary' | 'reward' | 'progress' | 'error'
export function Chip({ children, icon, tone = 'neutral' }: { children: React.ReactNode; icon?: IconName; tone?: Tone }) {
  return <span className={`chip ${tone}`}>{icon && <Icon name={icon} size={16} />}{children}</span>
}

/** Testers must keep the app installed this many days in a row (Google's closed-testing rule for new accounts). */
export const VERIFY_DAYS = 14
export const daysSince = (iso?: string | null) => (iso ? Math.max(0, Math.floor((Date.now() - new Date(iso).getTime()) / 86_400_000)) : 0) // max: DB clock can run ahead of ours
/** Days done in the current run: 0 until installed, 14 when verified. */
export const testDays = (s: TesterStatus, streak?: string | null) =>
  s === 'verified' ? VERIFY_DAYS : s === 'installed' ? Math.min(daysSince(streak), VERIFY_DAYS - 1) : 0

// feedback/pending are retired enum values (old self-reported steps); kept so the type stays exhaustive.
const status: Record<TesterStatus, [string, Tone, IconName]> = {
  joined: ['Waiting for install', 'neutral', 'clock'],
  installed: ['Testing', 'progress', 'phone'],
  feedback: ['Testing', 'progress', 'phone'],
  pending: ['Testing', 'progress', 'phone'],
  verified: ['Verified', 'primary', 'check'],
  rejected: ['Removed', 'error', 'close'],
}
export function StatusChip({ s }: { s: TesterStatus }) {
  const [label, tone, icon] = status[s]
  return <Chip tone={tone} icon={icon}>{label}</Chip>
}

/** One line under a tester's status: what happens next. */
/** Info icon; the text shows on hover, focus or tap (CSS only). Keeps long explanations out of the layout. */
export function Tip({ text }: { text: string }) {
  return (
    <span className="tip">
      <button type="button" className="tip-btn" aria-label={text}><Icon name="info" size={15} /></button>
      <span className="tip-text" aria-hidden="true">{text}</span>
    </span>
  )
}

/** m (host view): the tester's own sub-steps. */
export function statusHint(s: TesterStatus, streak?: string | null, m?: { group_at: string | null; optin_at: string | null; last_seen: string | null }) {
  if (s === 'verified') return '+1 credit earned'
  if (s === 'rejected') return 'Removed by the host'
  if (s === 'joined') return m?.optin_at ? 'Opted in · not installed yet' : m?.group_at ? 'Joined the group · not opted in yet' : 'Opt in and install from Google Play'
  if (daysSince(streak) >= VERIFY_DAYS) return `${VERIFY_DAYS} days done · claim your credit`
  const left = VERIFY_DAYS - testDays(s, streak)
  return `Day ${VERIFY_DAYS - left + 1} of ${VERIFY_DAYS} · ${left} to go`
}

/** Circular 14-day meter: day number inside, a check when verified. */
export function ProgressRing({ s, streak, size = 48 }: { s: TesterStatus; streak?: string | null; size?: number }) {
  const days = testDays(s, streak)
  const r = 15.5, c = 2 * Math.PI * r
  const inner = s === 'verified' ? <Icon name="check" size={size * 0.42} />
    : s === 'rejected' ? <Icon name="close" size={size * 0.38} />
    : s === 'joined' ? <Icon name="clock" size={size * 0.4} />
    : <b>{days + 1}</b>
  return (
    <span className={`ring ${s}`} style={{ width: size, height: size, fontSize: size * 0.34 }}
      role="img" aria-label={s === 'installed' ? `Day ${days + 1} of ${VERIFY_DAYS}, ${VERIFY_DAYS - days - 1} to go` : status[s][0]}>
      <svg viewBox="0 0 36 36" aria-hidden="true">
        <circle cx="18" cy="18" r={r} className="track" />
        <circle cx="18" cy="18" r={r} className="fill" strokeDasharray={c}
          strokeDashoffset={c * (1 - (s === 'rejected' ? 1 : Math.max(days, s === 'installed' ? 0.4 : 0) / VERIFY_DAYS))} />
      </svg>
      {inner}
    </span>
  )
}

/** "Day 3 of 14" bar for a tester's current run. */
export function TestProgress({ s, streak }: { s: TesterStatus; streak?: string | null }) {
  const days = testDays(s, streak)
  const label = s === 'verified' ? 'All 14 days done' : s === 'installed' ? `Day ${days + 1} of ${VERIFY_DAYS}` : s === 'rejected' ? 'Removed by the host' : 'Not installed yet'
  return (
    <div className="seats">
      <div><span>{label}</span>{s === 'installed' && <span>{VERIFY_DAYS - days} to go</span>}</div>
      <div className={`bar${s === 'rejected' ? ' bad' : ''}`} role="progressbar" aria-label="Days tested" aria-valuemin={0} aria-valuemax={VERIFY_DAYS} aria-valuenow={days}>
        <i style={{ width: `${(days / VERIFY_DAYS) * 100}%` }} />
      </div>
    </div>
  )
}

export function SeatBar({ filled, seats }: { filled: number; seats: number }) {
  const left = seats - filled
  return (
    <div className="seats">
      <div><span>{filled} of {seats} seats</span><span>{left ? `${left} left` : 'Full'}</span></div>
      <div className="bar" role="progressbar" aria-label="Seats filled" aria-valuemin={0} aria-valuemax={seats} aria-valuenow={filled}>
        <i style={{ width: `${(filled / seats) * 100}%` }} />
      </div>
    </div>
  )
}

export function Note({ error }: { error?: string }) {
  return error ? <p className="note error" role="alert">{error}</p> : null
}

/** "+1" reward badge: what a tester earns from a table. */
export function Reward({ big }: { big?: boolean }) {
  return <span className={`reward${big ? ' big' : ''}`} title="Earn 1 credit when verified"><Icon name="coin" size={big ? 20 : 18} />1</span>
}
/** One arc per seat, taken ones filled, "taken/total" inside. Smooth arc past 24 seats. */
export function SeatDial({ filled, seats, size = 56 }: { filled: number; seats: number; size?: number }) {
  const full = filled >= seats
  const r = 15.5, gap = 2, seg = 100 / seats
  return (
    <span className={`seat-dial${full ? ' full' : ''}`} style={{ width: size, height: size, fontSize: size * 0.29 }}
      role="img" aria-label={`${filled} of ${seats} seats taken`}>
      <svg viewBox="0 0 36 36" aria-hidden="true">
        {seats <= 24
          ? Array.from({ length: seats }, (_, i) => (
              <circle
                key={i} cx="18" cy="18" r={r} pathLength={100}
                className={`seat ${i < filled ? 'taken' : i === filled ? 'open next' : 'open'}`}
                style={{ '--i': i } as React.CSSProperties}
                strokeDasharray={`${seg - gap} ${100 - seg + gap}`} strokeDashoffset={-i * seg}
              />
            ))
          : <>
              <circle cx="18" cy="18" r={r} className="track" />
              <circle cx="18" cy="18" r={r} className="fill" pathLength={100} strokeLinecap="round"
                strokeDasharray={`${(filled / seats) * 100} 100`} />
            </>}
      </svg>
      <b>{filled}</b><small>/{seats}</small>
    </span>
  )
}

export function TableCard({ t }: { t: Table }) {
  const full = t.filled >= t.seats
  const s = t.myStatus
  const host = t.mine ? 'You' : t.owner.display_name
  return (
    <Link href={`/tables/${t.slug}`} className={`table-card${s ? ` is-${s}` : ''}`}>
      <header className="tc-head">
        <AppIcon app={t.app} size={52} />
        <div className="tc-title">
          <Category id={t.app.category} />
          <strong>{t.app.name}</strong>
        </div>

        
        {s
          ? <ProgressRing s={s} streak={t.myStreak} size={52} />
          : <SeatDial filled={t.filled} seats={t.seats} />}
      </header>
      <footer className="tc-foot">

        
        <span className="tc-host" title={t.hostTests ? `Tests ${t.hostTests} app${t.hostTests === 1 ? '' : 's'}` : undefined}>
          <span className="tc-avatar" style={{ background: colorFor(host) }} aria-hidden="true">{host[0]?.toUpperCase()}</span>
          <span className="tc-name">{host}</span>
        </span>


        {s ? <StatusChip s={s} /> : t.mine ? <Chip tone="primary">Hosting</Chip> : full ? <Chip>Full</Chip> : <Reward />}
      </footer>
    </Link>
  )
}