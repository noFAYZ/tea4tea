'use client'
import { APP_CATEGORIES, GAME_CATEGORIES, categoryLabel } from '@/utils/categories'
import { setAppCategory } from '../actions'

// Native select that saves on change. Play's API has no category, so owners set it here (or it's scraped when live).
export default function CategorySelect({ id, value }: { id: string; value: string | null }) {
  return (
    <form action={setAppCategory.bind(null, id)}>
      <select
        className="select" name="category" defaultValue={value ?? ''} aria-label="App category"
        onChange={e => e.currentTarget.form?.requestSubmit()}
      >
        <option value="" disabled>Choose category…</option>
        <optgroup label="Apps">{APP_CATEGORIES.map(c => <option key={c} value={c}>{categoryLabel(c)}</option>)}</optgroup>
        <optgroup label="Games">{GAME_CATEGORIES.map(c => <option key={c} value={c}>{categoryLabel(c)}</option>)}</optgroup>
      </select>
    </form>
  )
}
