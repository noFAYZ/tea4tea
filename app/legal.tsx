import Link from 'next/link'
import Brand from './brand'

// ponytail: placeholder inbox; set a real address you read before publishing these pages.
export const CONTACT_EMAIL = 'support@tea4tea.app'
export const EFFECTIVE = 'December 9, 2026'

/** Shared shell for /privacy and /terms: plain, readable, linkable sections. */
export function LegalPage({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <>
      <header className="nav"><Brand href="/" /></header>
      <main className="legal">
        <p className="eyebrow">Effective {EFFECTIVE}</p>
        <h1 className="headline">{title}</h1>
        {children}
        <p className="legal-foot">
          Questions? Email <a href={`mailto:${CONTACT_EMAIL}`}>{CONTACT_EMAIL}</a> ·{' '}
          <Link href="/privacy">Privacy</Link> · <Link href="/terms">Terms</Link>
        </p>
      </main>
    </>
  )
}
