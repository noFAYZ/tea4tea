// Fills (or resets) the Play-review demo account with realistic data. Everything it makes is flagged demo, so only
// demo accounts can see it (supabase/009_demo.sql). Run again anytime to reset after a review.
// Usage: node scripts/demo.mjs <demo account email>      (reads .env.local; needs SUPABASE_SECRET_KEY)
import fs from 'node:fs'

const env = Object.fromEntries(fs.readFileSync(new URL('../.env.local', import.meta.url), 'utf8').split(/\r?\n/)
  .filter(l => l.includes('=') && !l.startsWith('#')).map(l => [l.slice(0, l.indexOf('=')).trim(), l.slice(l.indexOf('=') + 1).trim()]))
const SB = env.NEXT_PUBLIC_SUPABASE_URL, K = env.SUPABASE_SECRET_KEY
const h = { apikey: K, Authorization: `Bearer ${K}`, 'Content-Type': 'application/json', Prefer: 'return=representation' }
async function api(path, method = 'GET', body) {
  const r = await fetch(SB + path, { method, headers: h, body: body && JSON.stringify(body) })
  const t = await r.text()
  if (!r.ok) throw new Error(`${method} ${path}: ${r.status} ${t}`)
  return t ? JSON.parse(t) : null
}
const ago = d => new Date(Date.now() - d * 864e5).toISOString()
const HELPER = '@demo.tea4tea.test' // helper testers/hosts; nobody signs in as them

const email = process.argv[2]
if (!email) throw new Error('Usage: node scripts/demo.mjs <demo account email>')
const users = (await api('/auth/v1/admin/users?per_page=1000')).users
const me = users.find(u => u.email === email)
if (!me) throw new Error(`No account ${email}`)

// Reset: drop the demo account's apps/tables and every helper account.
await api('/rest/v1/rpc/delete_account', 'POST', { p_user: me.id })
for (const u of users.filter(u => u.email.endsWith(HELPER))) {
  await api('/rest/v1/rpc/delete_account', 'POST', { p_user: u.id })
  await api(`/auth/v1/admin/users/${u.id}`, 'DELETE')
}
await api('/rest/v1/table_members?user_id=eq.' + me.id, 'DELETE')

const NAMES = ['Maya Chen', 'Leo Okafor', 'Priya Nair', 'Sam Weller', 'Noor Haddad', 'Jonas Berg', 'Ana Souza', 'Kenji Mori']
const ids = []
for (const name of NAMES) {
  const u = await api('/auth/v1/admin/users', 'POST', {
    email: name.split(' ')[0].toLowerCase() + HELPER, password: crypto.randomUUID(), email_confirm: true, user_metadata: { display_name: name },
  })
  ids.push(u.id)
}
await api(`/rest/v1/profiles?id=in.(${[...ids, me.id]})`, 'PATCH', { demo: true, onboarded_at: new Date().toISOString() })
await api(`/rest/v1/profiles?id=eq.${me.id}`, 'PATCH', { credits: 18 })

// [owner (-1 = demo account), name, category, short description, seats, created days ago]
const APPS = [
  [-1, 'TrailMix', 'TRAVEL_AND_LOCAL', 'Hikes picked for your mood', 12, 6],
  [-1, 'Pocket Budget', 'FINANCE', 'Every coin, in its place', 0, 0], // an app with no table yet
  [0, 'Lumen Notes', 'PRODUCTIVITY', 'Notes that think with you', 12, 12],
  [1, 'Pixel Paws', 'GAME_CASUAL', 'Raise a tiny pixel pet', 12, 18],
  [2, 'BrewLog', 'FOOD_AND_DRINK', 'Dial in the perfect cup', 10, 2],
  [3, 'Habitly', 'PRODUCTIVITY', 'Tiny habits, big streaks', 12, 1],
  [4, 'Moodboard', 'ART_AND_DESIGN', 'Collect what inspires you', 10, 3],
  [5, 'SleepWell', 'HEALTH_AND_FITNESS', 'Wind down, wake up better', 12, 4],
]
const table = {}
for (const [o, name, category, short, seats, days] of APPS) {
  const owner = o < 0 ? me.id : ids[o]
  const pkg = 'xyz.fayzan.demo.' + name.toLowerCase().replace(/\W/g, '')
  const [app] = await api('/rest/v1/apps', 'POST', { owner_id: owner, package_name: pkg, name, category, short_description: short, description: short + '.' })
  if (seats) table[name] = (await api('/rest/v1/tables', 'POST', { app_id: app.id, owner_id: owner, seats, created_at: ago(days) }))[0].id
}

const members = []
const add = (name, user, status, streakDays) => members.push({
  table_id: table[name], user_id: user, status, joined_at: ago((streakDays ?? 0) + 1),
  streak_start: streakDays == null ? null : ago(streakDays), last_seen: streakDays == null ? null : ago(0.1),
})
// The demo account as a tester: one in progress, one verified, one waiting to install.
add('Lumen Notes', me.id, 'installed', 9)
add('Pixel Paws', me.id, 'verified', 15)
add('BrewLog', me.id, 'joined')
// Testers on the demo account's own table, at every stage.
add('TrailMix', ids[0], 'verified', 15); add('TrailMix', ids[1], 'installed', 11); add('TrailMix', ids[2], 'installed', 6)
add('TrailMix', ids[3], 'installed', 2); add('TrailMix', ids[4], 'joined'); add('TrailMix', ids[6], 'joined')
// Some life on the other tables.
for (const [name, n] of [['Lumen Notes', 6], ['Pixel Paws', 9], ['BrewLog', 3], ['Habitly', 4], ['Moodboard', 2], ['SleepWell', 7]]) {
  const owner = ids[APPS.find(a => a[1] === name)[0]]
  for (const u of ids.filter(u => u !== owner).slice(0, n)) add(name, u, 'installed', 3)
}
await api('/rest/v1/table_members', 'POST', members)
for (const id of Object.values(table))
  await api(`/rest/v1/tables?id=eq.${id}`, 'PATCH', { filled: members.filter(m => m.table_id === id).length })

console.log(`Demo ready for ${email}: ${Object.keys(table).length} tables, ${members.length} seats taken, 18 credits.`)
