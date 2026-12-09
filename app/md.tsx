'use client'
import { useEffect } from 'react'
import type { HTMLAttributes } from 'react'

// Lit custom elements touch `customElements` at import time, so load them in the browser only.
// Add an import here (and to the :not(:defined) list in globals.css) when you use a new component.
export default function Md() {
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
