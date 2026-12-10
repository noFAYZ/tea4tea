'use client'
import { useState, useTransition } from 'react'
import { APP_CATEGORIES, GAME_CATEGORIES, categoryLabel } from '@/utils/categories'
import { setAppCategory } from '../actions'

// Saves on change. Controlled, not a <form action>: React resets a form after its action, which snapped the
// select back to the old category. Play's API has no category, so owners set it here (or it's scraped when live).
export default function CategorySelect({ id, value }: { id: string; value: string | null }) {
  const [category, setCategory] = useState(value ?? '')
  const [saving, start] = useTransition()
  return (
    <select
      className={`cat-select${category ? '' : ' empty'}`} value={category} aria-label="App category" aria-busy={saving}
      onChange={e => { const c = e.target.value; setCategory(c); start(() => setAppCategory(id, c)) }}
    >
      <option value="" disabled>Set category</option>
      <optgroup label="Apps">{APP_CATEGORIES.map(c => <option key={c} value={c}>{categoryLabel(c)}</option>)}</optgroup>
      <optgroup label="Games">{GAME_CATEGORIES.map(c => <option key={c} value={c}>{categoryLabel(c)}</option>)}</optgroup>
    </select>
  )
}
