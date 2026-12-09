import { createCipheriv, createDecipheriv, createHash, randomBytes } from 'node:crypto'

// AES-256-GCM for secrets at rest (Google refresh tokens). Key is derived from SUPABASE_SECRET_KEY,
// ponytail: rotating that key invalidates stored tokens (users just reconnect); use a dedicated key if that matters.
const key = () => createHash('sha256').update(`tea4tea:seal:${process.env.SUPABASE_SECRET_KEY}`).digest()

export function seal(plain: string) {
  const iv = randomBytes(12)
  const c = createCipheriv('aes-256-gcm', key(), iv)
  const data = Buffer.concat([c.update(plain, 'utf8'), c.final()])
  return [iv, c.getAuthTag(), data].map(b => b.toString('base64url')).join('.')
}

export function unseal(sealed: string) {
  const [iv, tag, data] = sealed.split('.').map(p => Buffer.from(p, 'base64url'))
  const d = createDecipheriv('aes-256-gcm', key(), iv)
  d.setAuthTag(tag)
  return Buffer.concat([d.update(data), d.final()]).toString('utf8')
}
