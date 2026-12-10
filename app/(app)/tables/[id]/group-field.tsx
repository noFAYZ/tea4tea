'use client'
import { useEffect, useState } from 'react'
import { Icon } from '@/app/icons'

/** Saved group shows as a link with an edit button; editing (or no group yet) shows the field. */
export default function GroupField({ group, href, action }: { group: string | null; href: string | null; action: (form: FormData) => Promise<void> }) {
  const [editing, setEditing] = useState(!group)
  useEffect(() => setEditing(!group), [group]) // a successful save changes the prop: back to view mode
  if (!editing && group) return (
    <div className="group-view">
      <a href={href ?? undefined} target="_blank" rel="noreferrer">{group}<Icon name="external" size={14} /></a>
      <button type="button" className="info-btn" aria-label="Edit group" title="Edit" onClick={() => setEditing(true)}><Icon name="edit" size={18} /></button>
    </div>
  )
  return (
    <form action={action} className="row group-edit">
      <md-outlined-text-field inputmode="" type="text" autocomplete="off" name="group" aria-label="Group email or link" value={group ?? ''} placeholder="testers@googlegroups.com" />
      <md-filled-tonal-button type="submit">Save</md-filled-tonal-button>
      {group && <md-text-button type="button" onClick={() => setEditing(false)}>Cancel</md-text-button>}
    </form>
  )
}
