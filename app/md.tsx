'use client'
import { useEffect } from 'react'
import { useRouter } from 'next/navigation'
import type { HTMLAttributes } from 'react'

// Lit custom elements touch `customElements` at import time, so load them in the browser only.
// Add an import here (and to the :not(:defined) list in globals.css) when you use a new component.
export default function Md() {
  const router = useRouter()
  // md-*-button href renders an <a> in its shadow root, which reloads the whole page: route in-app pages client-side.
  useEffect(() => {
    const go = (e: MouseEvent) => {
      if (e.button || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return
      const btn = (e.target as Element).closest?.('[href]')
      const href = btn?.tagName.startsWith('MD-') ? btn.getAttribute('href') : null
      if (!href?.startsWith('/') || /^\/(api|auth)\//.test(href) || /\.\w+$/.test(href.split(/[?#]/)[0]) || btn!.hasAttribute('target')) return
      e.preventDefault()
      router.push(href)
    }
    document.addEventListener('click', go, true)
    return () => document.removeEventListener('click', go, true)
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
