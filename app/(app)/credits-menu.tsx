'use client'
import { useRef, useState } from 'react'
import Link from 'next/link'
import { Icon } from '@/app/icons'

const PACKS = [
  { credits: 12, price: 10, was: 12, tag: 'Popular' },
  { credits: 30, price: 20, tag: 'Best value' },
] as const
// ponytail: no payment provider yet. Set NEXT_PUBLIC_CREDITS_CHECKOUT_URL (e.g. a Stripe Payment Link) to enable
// Buy; crediting the account still needs that provider's webhook calling a server-side "add credits" function.
const CHECKOUT = process.env.NEXT_PUBLIC_CREDITS_CHECKOUT_URL

/** Header credits pill → dropdown: balance up top, two packs, one buy button. */
/** [pending]: tests in progress; each becomes +1 on its day 14. */
export default function CreditsMenu({ credits, pending }: { credits: number; pending: number }) {
  const btn = useRef<HTMLButtonElement>(null)
  const pop = useRef<HTMLDivElement>(null)
  const [pick, setPick] = useState(0)
  const p = PACKS[pick]
  // Native popover (closes on outside click / Esc); pin it under the pill.
  const place = () => {
    const r = btn.current!.getBoundingClientRect()
    Object.assign(pop.current!.style, { top: `${r.bottom + 8}px`, right: `${Math.max(8, innerWidth - r.right)}px` })
  }
  return (
    <>
      <button ref={btn} className="credits" popoverTarget="credits-pop" onClick={place} title={`${credits} credits${pending ? `, ${pending} pending` : ''}`}>
        <Icon name="coin" />
        {credits}
        <span className="sr-only"> credits</span>
        {pending > 0 && <small className="pending">+{pending}<span className="sr-only"> pending</span></small>}
      </button>
      <div ref={pop} id="credits-pop" popover="auto" className="credits-pop">
        <div className="wallet-hero">
          <span className="sr-only">Balance:</span>
          <b>{credits}</b>
          <span>credits</span>
          <Icon name="coin" size={72} />
        </div>
        {pending > 0 && <p className="wallet-pending">+{pending} on the way · each lands when its test reaches day 14</p>}

        <div className="packs" role="radiogroup" aria-label="Top up">
          {PACKS.map((x, i) => (
            <button key={x.credits} type="button" role="radio" aria-checked={pick === i} onClick={() => setPick(i)}>
              <span className="pack-coin"><Icon name="coin" size={18} /></span>
              <span className="pack-amount"><b>{x.credits}</b> credits</span>
              <span className="pack-tag">{x.tag}</span>
              <span className="pack-price">
                {'was' in x && <s>${x.was}</s>}
                <b>${x.price}</b>
              </span>
            </button>
          ))}
        </div>

        {CHECKOUT ? (
          <md-filled-button href={`${CHECKOUT}${CHECKOUT.includes('?') ? '&' : '?'}credits=${p.credits}`}>Buy for ${p.price}</md-filled-button>
        ) : (
          <md-filled-button disabled>Buy for ${p.price} · soon</md-filled-button>
        )}
        <Link href="/home" className="earn">or earn free by testing →</Link>
      </div>
    </>
  )
}
