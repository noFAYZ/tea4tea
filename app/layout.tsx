import type { Metadata } from 'next'
import { Fraunces, Plus_Jakarta_Sans } from 'next/font/google'
import { cookies } from 'next/headers'
import Md from './md'
import './globals.css'

const display = Fraunces({ subsets: ['latin'], axes: ['SOFT', 'opsz'], style: ['normal', 'italic'], variable: '--font-display' })
const sans = Plus_Jakarta_Sans({ subsets: ['latin'], variable: '--font-sans' })

export const metadata: Metadata = { title: 'tea4tea', description: 'Good things are better shared.' }

export default async function RootLayout({ children }: { children: React.ReactNode }) {
  // The palette uses light-dark(), so forcing a theme is just pinning color-scheme. Read server-side: no flash.
  const theme = (await cookies()).get('theme')?.value
  return (
    <html lang="en" className={`${display.variable} ${sans.variable}`} style={theme === 'light' || theme === 'dark' ? { colorScheme: theme } : undefined}>
      <body>
        <Md />
        {children}
      </body>
    </html>
  )
}
