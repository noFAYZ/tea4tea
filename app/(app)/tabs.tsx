'use client'
import { useEffect, useState } from 'react'

type TabDef = { key: string; label: string; count: number; href: string }

/** Segmented tabs whose panels are all rendered by the server: switching is instant, the URL keeps ?tab= for links and reloads. */
export default function TabPanels({ label, tabs, initial, panels, actions }: {
  label: string
  tabs: TabDef[]
  initial: string
  panels: Record<string, React.ReactNode>
  actions?: Record<string, React.ReactNode>
}) {
  const [tab, setTab] = useState(initial)
  useEffect(() => setTab(initial), [initial]) // a server redirect to ?tab=… still wins
  return (
    <>
      <div className="tab-row center">
        <nav className="seg center" aria-label={label}>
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
        {actions?.[tab]}
      </div>
      {panels[tab]}
    </>
  )
}
