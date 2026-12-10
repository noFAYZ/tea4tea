import type { NextConfig } from 'next'

const nextConfig: NextConfig = {
  // Fully prefetched links (the main menu) count as static: keep them 30s too, not the 5-minute default.
  // Revisiting a tab within 30s reuses the page already in the browser (instant); server actions'
  // revalidatePath still clears it, so your own changes show right away.
  experimental: { staleTimes: { dynamic: 30, static: 30 } },
  // Host a table is a modal now (app/(app)/host.tsx); old links to its page land on Home.
  redirects: async () => [{ source: '/tables/new', destination: '/home', permanent: false }],
}

export default nextConfig
