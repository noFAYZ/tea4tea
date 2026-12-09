import { redirect } from 'next/navigation'

// The table list lives on Home now; keep old /tables links working.
export default async function Tables({ searchParams }: { searchParams: Promise<{ tab?: string }> }) {
  const { tab } = await searchParams
  redirect(tab ? `/home?tab=${encodeURIComponent(tab)}` : '/home')
}
