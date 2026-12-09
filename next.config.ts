import type { NextConfig } from 'next'

const nextConfig: NextConfig = {
  // Revisiting a tab within 30s reuses the page already in the browser (instant); server actions'
  // revalidatePath still clears it, so your own changes show right away.
  experimental: { staleTimes: { dynamic: 30 } },
}

export default nextConfig
