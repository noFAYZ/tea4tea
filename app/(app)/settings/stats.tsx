import { createClient } from '@/utils/supabase/server'

// Settings → Your stats. One RPC (supabase/015_stats.sql my_stats) gives the same numbers as the Android app.
type Week = { week: string; in: number; out: number }
type Stats = {
  credits: number; earned: number; bonus: number; spent: number
  tests_verified: number; tests_active: number
  tables: number; seats: number; filled: number; testers_testing: number; testers_verified: number
  weeks: Week[]
}

export default async function YourStats() {
  const { data, error } = await (await createClient()).rpc('my_stats')
  if (error || !data) return <p className="muted">Couldn’t load your stats.</p>
  const s = data as Stats
  const tiles: [string, number | string, string?][][] = [
    [['Balance', s.credits, 'lime'], ['Earned testing', s.earned], ['Bonus & refunds', s.bonus], ['Spent on testers', s.spent]],
    [['Tests verified', s.tests_verified], ['Tests in progress', s.tests_active], ['Tables hosted', s.tables], ['Seats filled', `${s.filled}/${s.seats}`]],
  ]
  return (
    <div className="stats">
      {tiles.map((row, i) => (
        <div key={i} className="stat-grid">
          {row.map(([label, value, tone]) => <div key={label} className={`stat-tile${tone ? ` ${tone}` : ''}`}><b>{value}</b><span>{label}</span></div>)}
        </div>
      ))}
      <CreditsChart weeks={s.weeks} />
    </div>
  )
}

/** Credits in (up, blue) and out (down, orange) per week, last 8 weeks. Position and the legend carry identity, not just colour. */
function CreditsChart({ weeks }: { weeks: Week[] }) {
  const W = 560, H = 168, mid = 76, half = 62, slot = W / weeks.length, bw = 22
  const max = Math.max(1, ...weeks.flatMap(w => [w.in, w.out]))
  const day = (d: string) => new Date(d + 'T00:00:00').toLocaleDateString([], { month: 'short', day: 'numeric' })
  // A bar anchored on the baseline with its data end rounded (4px).
  const bar = (x: number, h: number, up: boolean) => {
    if (h <= 0) return ''
    const r = Math.min(4, h), y0 = mid + (up ? -1 : 1), y1 = up ? y0 - h : y0 + h, s = up ? 1 : -1
    return `M${x},${y0}V${y1 + s * r}Q${x},${y1} ${x + r},${y1}H${x + bw - r}Q${x + bw},${y1} ${x + bw},${y1 + s * r}V${y0}Z`
  }
  const empty = weeks.every(w => !w.in && !w.out)
  return (
    <figure className="credit-chart">
      <figcaption>
        <strong>Credits per week</strong>
        <span className="legend"><i className="in" />In <i className="out" />Out</span>
      </figcaption>
      {empty ? <p className="muted">No credit activity in the last 8 weeks.</p> : (
        <svg viewBox={`0 0 ${W} ${H}`} role="img" aria-label="Credits in and out per week, last 8 weeks">
          <line x1="0" x2={W} y1={mid} y2={mid} className="base" />
          {weeks.map((w, i) => {
            const x = i * slot + (slot - bw) / 2
            return (
              <g key={w.week} className="wk">
                <title>{`Week of ${day(w.week)}: +${w.in} in, −${w.out} out`}</title>
                <rect x={i * slot} y="0" width={slot} height={H - 20} className="hit" />
                <path d={bar(x, (w.in / max) * half, true)} className="in" />
                <path d={bar(x, (w.out / max) * half, false)} className="out" />
                {i % 2 === weeks.length % 2 ? null : <text x={i * slot + slot / 2} y={H - 4} textAnchor="middle">{day(w.week)}</text>}
              </g>
            )
          })}
        </svg>
      )}
      <table className="sr-only">
        <caption>Credits per week</caption>
        <thead><tr><th>Week of</th><th>In</th><th>Out</th></tr></thead>
        <tbody>{weeks.map(w => <tr key={w.week}><td>{day(w.week)}</td><td>{w.in}</td><td>{w.out}</td></tr>)}</tbody>
      </table>
    </figure>
  )
}
