'use server'
import { revalidatePath } from 'next/cache'
import { cookies } from 'next/headers'
import { NEXT_COOKIE, sharedTable } from '@/utils/landing'
import { redirect } from 'next/navigation'
import type { FormState } from '@/app/actions'
import { isCategory } from '@/utils/categories'
import { deleteConnection, getAccessToken, importPlayApps } from '@/utils/play'
import { createAdminClient } from '@/utils/supabase/admin'
import { createClient, getUser } from '@/utils/supabase/server'
import { getMyApps, getProfile } from './queries'

// Credit/seat rules live in the Postgres functions (supabase/schema.sql); these just call them.

/** What the Host a table modal needs (app/(app)/host.tsx): your apps and credits. */
export async function hostData() {
  const [apps, { credits }] = await Promise.all([getMyApps(), getProfile()])
  return { apps, credits }
}

export async function createTable(_: FormState, form: FormData): Promise<FormState> {
  const supabase = await createClient()
  const { data, error } = await supabase.rpc('create_table', {
    p_app: String(form.get('app') ?? ''),
    p_seats: Number(form.get('seats')),
    p_notes: String(form.get('notes') ?? ''),
  })
  if (error) return { error: error.message }
  // The form already checks the group's shape. If the database still refuses it, the table stays open
  // and its page shows the empty group field to try again (an error here would invite a duplicate table).
  const group = String(form.get('group') ?? '').trim()
  if (group) await supabase.rpc('set_table_group', { p_table: data, p_group: group })
  return back(data, null)
}

export async function joinTable(id: string) {
  const { error } = await (await createClient()).rpc('join_table', { p_table: id })
  await back(id, error)
}

// Tester ticks (or unticks) a sub-step of getting access: group | optin | install (supabase/010_steps.sql).
export async function setStep(id: string, step: 'group' | 'optin' | 'install', done: boolean) {
  const { error } = await (await createClient()).rpc('set_step', { p_table: id, p_step: step, p_done: done })
  await back(id, error)
}

// Re-read the table: the phone reports installs on its own (on open, and twice a day); the web can't reach it.
export async function refreshTable(id: string) {
  await back(id, null)
}

// 14 days after a self-reported install: verified, +1 credit.
export async function claimCredit(id: string) {
  const { error } = await (await createClient()).rpc('claim_credit', { p_table: id })
  await back(id, error)
}

// Host removes a tester; the seat opens up again (no refund).
export async function rejectTester(tableId: string, userId: string) {
  const { error } = await (await createClient()).rpc('reject_member', { p_table: tableId, p_user: userId })
  await back(tableId, error)
}

// Tester gives up their seat (verified testers keep theirs).
export async function leaveTable(id: string) {
  const { error } = await (await createClient()).rpc('leave_table', { p_table: id })
  if (error) await back(id, error)
  revalidatePath('/', 'layout')
  redirect('/home?tab=joined')
}

// Host deletes a table; never-taken seats are refunded by the database.
export async function deleteTable(id: string) {
  const { error } = await (await createClient()).rpc('delete_table', { p_table: id })
  if (error) await back(id, error)
  revalidatePath('/', 'layout')
  redirect('/profile?tab=hosting')
}

// Host names a Google Group testers join (the database normalizes and checks it); empty clears it.
export async function setTableGroup(id: string, form: FormData) {
  const { error } = await (await createClient()).rpc('set_table_group', { p_table: id, p_group: String(form.get('group') ?? '') })
  await back(id, error)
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

async function back(id: string, error: { message: string } | null): Promise<never> {
  revalidatePath('/', 'layout')
  const { data } = await (await createClient()).from('tables').select('slug').eq('id', id).maybeSingle()
  const path = `/tables/${data?.slug ?? encodeURIComponent(id)}`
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

async function markOnboarded() {
  const user = await getUser()
  if (!user) redirect('/login')
  const sb = await createClient()
  const { error } = await sb.from('profiles').update({ onboarded_at: new Date().toISOString() }).eq('id', user.id)
  if (error) throw new Error(error.message) // otherwise the layout would bounce back to /welcome forever
  return sb
}

export async function finishOnboarding(goal: 'host' | 'test') {
  await markOnboarded()
  // Came in through a shared table link: go back to it.
  const shared = await sharedTable()
  if (shared) { (await cookies()).delete(NEXT_COOKIE); redirect(shared) }
  redirect(goal === 'host' ? '/profile?tab=apps&import=1' : '/home')
}

/** Welcome page's first step: join tea4tea's own table. Its page walks through group, opt-in and install. */
export async function startWithTea4tea(id: string) {
  const { error } = await (await markOnboarded()).rpc('join_table', { p_table: id })
  await back(id, error && !error.message.includes('already joined') ? error : null)
}

export async function setAppCategory(id: string, category: string) {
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
