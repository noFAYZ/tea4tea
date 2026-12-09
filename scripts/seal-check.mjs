// Self-check for utils/seal.ts. Run: node scripts/seal-check.mjs
import assert from 'node:assert/strict'

process.env.SUPABASE_SECRET_KEY = 'test-key'
const { seal, unseal } = await import('../utils/seal.ts')

const token = '1//0g-refresh-token_ü'
const a = seal(token)
assert.equal(unseal(a), token, 'round trip')
assert.notEqual(seal(token), a, 'random IV: same input, different ciphertext')
const [iv, tag, data] = a.split('.')
assert.throws(() => unseal([iv, tag, data.slice(0, -2) + (data.endsWith('A') ? 'BB' : 'AA')].join('.')), 'tampering is detected')
process.env.SUPABASE_SECRET_KEY = 'other-key'
assert.throws(() => unseal(a), 'wrong key is rejected')
console.log('seal ok')
