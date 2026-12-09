import { createClient } from '@supabase/supabase-js'

// Bypasses RLS. Server-only: import from server actions/route handlers, never from client components.
export const createAdminClient = () =>
  createClient(process.env.NEXT_PUBLIC_SUPABASE_URL!, process.env.SUPABASE_SECRET_KEY!, {
    auth: { persistSession: false, autoRefreshToken: false },
  })
