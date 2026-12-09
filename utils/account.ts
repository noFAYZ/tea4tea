import { deleteConnection } from './play'
import { createAdminClient } from './supabase/admin'

/** Deletes a user and everything they own. Google access is revoked first so no token outlives the account. */
export async function deleteAccount(userId: string) {
  await deleteConnection(userId)
  const admin = createAdminClient()
  const { error } = await admin.rpc('delete_account', { p_user: userId }) // tables, apps, freed seats
  if (error) throw new Error(error.message)
  const { error: authError } = await admin.auth.admin.deleteUser(userId) // profile, ledger, devices… cascade
  if (authError) throw new Error(authError.message)
}
