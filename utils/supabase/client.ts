import { createBrowserClient } from '@supabase/ssr'

// Browser client: same session cookies as the server, so RLS applies the same way. One per tab.
let client: ReturnType<typeof createBrowserClient> | undefined
export const browserClient = () =>
  (client ??= createBrowserClient(process.env.NEXT_PUBLIC_SUPABASE_URL!, process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY!))
