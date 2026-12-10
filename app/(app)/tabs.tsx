'use client'
import { useState } from 'react'

type TabDef = { key: string; label: string; count: number; href: string }

/** Tabs in a left column (a row on phones), the panel on the right. Panels are all rendered by the server: switching is instant, the URL keeps ?tab= for links and reloads. */
export default function TabPanels({ label, tabs, initial, panels, actions }: {
  label: string
  tabs: TabDef[]
  initial: string
  panels: Record<string, React.ReactNode>
  actions?: Record<string, React.ReactNode>
}) {
  const [tab, setTab] = useState(initial)
  // A server redirect to ?tab=… still wins: adopt a new initial during render (no effect, no extra paint).
  const [seen, setSeen] = useState(initial)
  if (seen !== initial) { setSeen(initial); setTab(initial) }
  return (
    <div className="tab-layout">
      <aside className="tab-side">
        <nav className="seg vertical" aria-label={label}>
          {tabs.map(t => (
            <a key={t.key} href={t.href} aria-current={t.key === tab ? 'page' : undefined}
              onClick={e => {
                if (e.metaKey || e.ctrlKey || e.shiftKey) return
                e.preventDefault()
                setTab(t.key)
                window.history.replaceState(null, '', t.href)
              }}>
              {t.label}<span>{t.count}</span>
            </a>
          ))}
        </nav>
      </aside>
      <div className="tab-panel">{panels[tab]}{actions?.[tab]}</div>
    </div>
  )
}
