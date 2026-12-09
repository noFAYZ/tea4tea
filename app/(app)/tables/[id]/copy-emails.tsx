'use client'
import { useState } from 'react'

export default function CopyEmails({ emails }: { emails: string[] }) {
  const [copied, setCopied] = useState(false)
  async function copy() {
    await navigator.clipboard.writeText(emails.join(', '))
    setCopied(true)
    setTimeout(() => setCopied(false), 2000)
  }
  return (
    <md-filled-tonal-button onClick={copy} disabled={!emails.length}>
      {copied ? 'Copied!' : `Copy ${emails.length} tester email${emails.length === 1 ? '' : 's'}`}
    </md-filled-tonal-button>
  )
}
