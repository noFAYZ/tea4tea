'use server'
import { deleteAccount } from '@/utils/account'
import { SIGNIN_PLAY_SCOPES } from '@/utils/play'
import { cookies, headers } from 'next/headers'
import { revalidatePath } from 'next/cache'
import { redirect } from 'next/navigation'
import { createClient } from '../utils/supabase/server'
import { landing, rememberTable } from '../utils/landing'

export type FormState = { error?: string; message?: string } | null

const callbackUrl = async () => `${(await headers()).get('origin')}/auth/callback`
const field = (f: FormData, k: string) => String(f.get(k) ?? '').trim()

export async function logIn(_: FormState, form: FormData): Promise<FormState> {
  const { error } = await (await createClient()).auth.signInWithPassword({
    email: field(form, 'email'),
    password: String(form.get('password') ?? ''),
  })
  if (error) return { error: error.message }
  redirect(await landing())
}

export async function signUp(_: FormState, form: FormData): Promise<FormState> {
  const { data, error } = await (await createClient()).auth.signUp({
    email: field(form, 'email'),
    password: String(form.get('password') ?? ''),
    options: { data: { full_name: field(form, 'name') }, emailRedirectTo: await callbackUrl() },
  })
  if (error) return { error: error.message }
  if (data.session) redirect(await landing()) // email confirmation disabled in Supabase
  return { message: 'Check your inbox to confirm your email.' }
}

export async function signInWithGoogle() {
  const { data, error } = await (await createClient()).auth.signInWithOAuth({
    provider: 'google',
    // Also asks for Google Play access (one consent instead of a separate "Connect" later); offline = refresh token.
    options: { redirectTo: await callbackUrl(), scopes: SIGNIN_PLAY_SCOPES, queryParams: { access_type: 'offline' } },
  })
  redirect(error ? `/login?error=${encodeURIComponent(error.message)}` : data.url)
}

/** Shared table page, signed out: remember the table, then sign up (or log in) and land back on it. */
export async function joinFromShare(slug: string, to: 'signup' | 'login') {
  await rememberTable(slug)
  redirect(`/${to}`)
}

export async function deleteMyAccount() {
  const supabase = await createClient()
  const { data: { user } } = await supabase.auth.getUser()
  if (!user) redirect('/login')
  try {
    await deleteAccount(user.id)
  } catch (e) {
    redirect(`/settings?error=${encodeURIComponent((e as Error).message)}#account`)
  }
  await supabase.auth.signOut({ scope: 'local' }).catch(() => {}) // the server session is already gone
  redirect('/')
}

export async function signOut() {
  await (await createClient()).auth.signOut()
  redirect('/')
}

export async function updateProfile(_: FormState, form: FormData): Promise<FormState> {
  const name = field(form, 'name')
  if (!name || name.length > 60) return { error: 'Name must be between 1 and 60 characters.' }
  const supabase = await createClient()
  const { data, error } = await supabase.auth.updateUser({ data: { display_name: name } })
  if (error) return { error: error.message }
  await supabase.from('profiles').update({ display_name: name }).eq('id', data.user.id) // shown to other users
  await supabase.auth.refreshSession() // the name is read from the JWT, so mint a fresh one
  revalidatePath('/', 'layout')
  return { message: 'Profile saved.' }
}

export async function changePassword(_: FormState, form: FormData): Promise<FormState> {
  const password = String(form.get('password') ?? '')
  if (password.length < 8) return { error: 'Password must be at least 8 characters.' }
  if (password !== form.get('confirm')) return { error: 'Passwords don’t match.' }
  const { error } = await (await createClient()).auth.updateUser({ password })
  return error ? { error: error.message } : { message: 'Password updated.' }
}

const THEMES = ['system', 'light', 'dark']
export async function setTheme(theme: string) {
  if (!THEMES.includes(theme)) return
  const jar = await cookies()
  if (theme === 'system') jar.delete('theme')
  else jar.set('theme', theme, { path: '/', maxAge: 60 * 60 * 24 * 365, sameSite: 'lax' })
}
