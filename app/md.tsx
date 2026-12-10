'use client'
import { useEffect } from 'react'
import { useRouter } from 'next/navigation'
import type { HTMLAttributes } from 'react'

// Lit custom elements touch `customElements` at import time, so load them in the browser only.
// Add an import here (and to the :not(:defined) list in globals.css) when you use a new component.
export default function Md() {
  const router = useRouter()
  // md-*-button href renders an <a> in its shadow root, which reloads the whole page: route in-app pages client-side.
  // Like <Link>, they also prefetch on hover/touch, so a page or modal (e.g. Host a table) opens without waiting.
  useEffect(() => {
    const inApp = (t: EventTarget | null) => {
      const btn = (t as Element)?.closest?.('[href]')
      const href = btn?.tagName.startsWith('MD-') ? btn.getAttribute('href') : null
      if (!href?.startsWith('/') || /^\/(api|auth)\//.test(href) || /\.\w+$/.test(href.split(/[?#]/)[0]) || btn!.hasAttribute('target')) return null
      return href
    }
    const go = (e: MouseEvent) => {
      if (e.button || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return
      const href = inApp(e.target)
      if (!href) return
      e.preventDefault()
      router.push(href)
    }
    const warm = (e: Event) => { const href = inApp(e.target); if (href) router.prefetch(href, { kind: 'full' }) } // hover = likely click: load it all; the router dedupes repeats
    document.addEventListener('click', go, true)
    document.addEventListener('pointerover', warm, { capture: true, passive: true })
    return () => { document.removeEventListener('click', go, true); document.removeEventListener('pointerover', warm, true) }
  }, [router])
  useEffect(() => {
    import('@material/web/button/filled-button.js')
    import('@material/web/button/filled-tonal-button.js')
    import('@material/web/button/outlined-button.js')
    import('@material/web/button/text-button.js')
    import('@material/web/textfield/outlined-text-field.js')
    import('@material/web/divider/divider.js')
    import('@material/web/menu/menu.js')
    import('@material/web/menu/menu-item.js')

    // md-* submit buttons patch event.submitter to themselves (custom elements can't be real submitters),
    // and React 19 form actions call new FormData(form, submitter), which throws on a non-native button.
    // The extra listener sits on the form itself, so it runs after md's capture patch and before React's bubble handler.
    // ponytail: drops the md button's name/value from FormData; give the form a hidden input if you ever need it.
    const fix = (e: Event) =>
      e.target!.addEventListener('submit', (ev) => {
        const s = (ev as SubmitEvent).submitter
        if (s && !(s instanceof HTMLButtonElement || s instanceof HTMLInputElement))
          Object.defineProperty(ev, 'submitter', { value: null })
      }, { once: true })
    document.addEventListener('submit', fix, true)
    return () => document.removeEventListener('submit', fix, true)
  }, [])
  return null
}

declare module 'react' {
  namespace JSX {
    interface IntrinsicElements {
      [tag: `md-${string}`]: HTMLAttributes<HTMLElement> & Record<string, unknown>
    }
  }
}
