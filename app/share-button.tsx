'use client'
import { useState } from 'react'
import { Icon } from './icons'

/** Share a table: the phone's share sheet on touch screens, otherwise copy the link. */
export default function ShareButton({ slug, title }: { slug: string; title: string }) {
  const [copied, setCopied] = useState(false)
  async function share() {
    const url = `${location.origin}/tables/${slug}`
    if (navigator.share && matchMedia('(pointer: coarse)').matches) {
      await navigator.share({ title, text: `Test ${title} on tea4tea and earn a credit`, url }).catch(() => {})
      return
    }
    await navigator.clipboard.writeText(url)
    setCopied(true)
    setTimeout(() => setCopied(false), 2000)
  }
  return (
    <button type="button" className="td-store td-share" onClick={share} aria-live="polite">
      <Icon name={copied ? 'check' : 'share'} size={15} />{copied ? 'Link copied' : 'Share'}
    </button>
  )
}
