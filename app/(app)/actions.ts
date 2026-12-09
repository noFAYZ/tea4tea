'use server'
import { revalidatePath } from 'next/cache'
import { redirect } from 'next/navigation'
import type { FormState } from '@/app/actions'
import { isCategory } from '@/utils/categories'
import { deleteConnection, getAccessToken, importPlayApps } from '@/utils/play'
import { createAdminClient } from '@/utils/supabase/admin'
import { createClient, getUser } from '@/utils/supabase/server'

// Credit/seat rules live in the Postgres functions (supabase/schema.sql); these just call them.

export async function createTable(_: FormState, form: FormData): Promise<FormState> {
  const { data, error } = await (await createClient()).rpc('create_table', {
    p_app: String(form.get('app') ?? ''),
    p_seats: Number(form.get('seats')),
    p_notes: String(form.get('notes') ?? ''),
  })
  if (error) return { error: error.message }
  revalidatePath('/', 'layout')
  redirect(`/tables/${data}`)
}

export async function joinTable(id: string) {
  const { error } = await (await createClient()).rpc('join_table', { p_table: id })
  back(id, error)
}

// Host removes a tester; the seat opens up again (no refund).
export async function rejectTester(tableId: string, userId: string) {
  const { error } = await (await createClient()).rpc('reject_member', { p_table: tableId, p_user: userId })
  back(tableId, error)
}

// Tester gives up their seat (verified testers keep theirs).
export async function leaveTable(id: string) {
  const { error } = await (await createClient()).rpc('leave_table', { p_table: id })
  if (error) back(id, error)
  revalidatePath('/', 'layout')
  redirect('/home?tab=joined')
}

// Host deletes a table; never-taken seats are refunded by the database.
export async function deleteTable(id: string) {
  const { error } = await (await createClient()).rpc('delete_table', { p_table: id })
  if (error) back(id, error)
  revalidatePath('/', 'layout')
  redirect('/home?tab=hosting')
}

// Host names a Google Group testers join (the database normalizes and checks it); empty clears it.
export async function setTableGroup(id: string, form: FormData) {
  const { error } = await (await createClient()).rpc('set_table_group', { p_table: id, p_group: String(form.get('group') ?? '') })
  back(id, error)
}

// ── Phones (the Android app registers itself on sign-in: /api/device/register) ──
export async function unlinkDevice(id: string) {
  const user = await getUser()
  if (!user) redirect('/login')
  await createAdminClient().from('devices').delete().eq('id', id).eq('user_id', user.id)
  revalidatePath('/', 'layout')
}

export async function setPlayEmail(_: FormState, form: FormData): Promise<FormState> {
  const email = String(form.get('play_email') ?? '').trim().toLowerCase()
  if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return { error: 'That doesn’t look like an email address.' }
  const user = await getUser()
  if (!user) redirect('/login')
  const { error } = await (await createClient()).from('profiles').update({ play_email: email || null }).eq('id', user.id)
  if (error) return { error: error.message }
  revalidatePath('/', 'layout')
  return { message: email ? 'Saved. Hosts will add this address.' : 'Saved. Hosts will use your sign-in email.' }
}

function back(id: string, error: { message: string } | null) {
  revalidatePath('/', 'layout')
  const path = `/tables/${encodeURIComponent(id)}`
  redirect(error ? `${path}?error=${encodeURIComponent(error.message)}` : path)
}

// Ownership proof: only packages the connected Google account can see in Play Console get inserted.
// Uses the admin client because clients have no insert rights on apps (see RLS).
export async function importApps(form: FormData) {
  const user = await getUser()
  if (!user) redirect('/login')
  const token = await getAccessToken(user.id)
  if (!token) redirect('/profile?tab=apps&import=1') // modal shows the connect step

  const error = await importPlayApps(user.id, form.getAll('pkg').map(String))
  if (error) redirect(`/profile?tab=apps&error=${encodeURIComponent(error)}`)
  revalidatePath('/profile')
  redirect('/profile?tab=apps')
}

export async function finishOnboarding(goal: 'host' | 'test') {
  const user = await getUser()
  if (!user) redirect('/login')
  const { error } = await (await createClient()).from('profiles').update({ onboarded_at: new Date().toISOString() }).eq('id', user.id)
  if (error) throw new Error(error.message) // otherwise the layout would bounce back to /welcome forever
  redirect(goal === 'host' ? '/profile?tab=apps&import=1' : '/home')
}

export async function setAppCategory(id: string, form: FormData) {
  const category = form.get('category')
  if (!isCategory(category)) return
  // RLS + column grant: only the owner, and only this column (supabase/003_app_details.sql).
  await (await createClient()).from('apps').update({ category }).eq('id', id)
  revalidatePath('/', 'layout')
}

export async function deleteApp(id: string) {
  // Also deletes the app's tables (refunding never-taken seats).
  const { error } = await (await createClient()).rpc('delete_app', { p_app: id })
  revalidatePath('/', 'layout')
  if (error) redirect(`/profile?tab=apps&error=${encodeURIComponent(error.message)}`)
}

export async function disconnectPlay() {
  const user = await getUser()
  if (!user) redirect('/login')
  await deleteConnection(user.id)
  revalidatePath('/settings')
}
