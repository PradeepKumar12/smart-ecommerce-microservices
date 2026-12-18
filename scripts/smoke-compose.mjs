import { randomBytes, randomUUID } from 'node:crypto'

const baseUrl = (process.env.SMOKE_BASE_URL || 'http://localhost:8080').replace(/\/+$/, '')
const email = `compose-smoke-${randomUUID()}@example.test`
const password = randomBytes(24).toString('base64url')

async function request(path, options = {}) {
  const response = await fetch(`${baseUrl}${path}`, {
    ...options,
    headers: {
      ...(options.body === undefined ? {} : { 'Content-Type': 'application/json' }),
      ...options.headers,
    },
    signal: AbortSignal.timeout(10_000),
  })
  const text = await response.text()
  let data
  try { data = text ? JSON.parse(text) : null } catch { data = text }
  if (!response.ok) {
    throw new Error(`${options.method || 'GET'} ${path} returned ${response.status}: ${JSON.stringify(data)}`)
  }
  return data
}

try {
  const registered = await request('/api/auth/register', {
    method: 'POST',
    body: JSON.stringify({ email, password }),
  })
  if (!registered.token || registered.user?.role !== 'ROLE_CUSTOMER') {
    throw new Error('Registration response did not contain a customer session.')
  }
  console.log('PASS customer registration')

  const login = await request('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify({ email, password }),
  })
  if (!login.token || login.user?.id !== registered.user.id) {
    throw new Error('Login did not return the registered customer.')
  }
  console.log('PASS customer login')

  const products = await request('/api/products?page=0&size=10', {
    headers: { Authorization: `Bearer ${login.token}` },
  })
  if (!Array.isArray(products.content) || typeof products.totalElements !== 'number') {
    throw new Error('Product search did not return the paginated response shape.')
  }
  console.log(`PASS product listing (${products.totalElements} total)`)
} catch (error) {
  console.error(`Compose smoke test failed: ${error.message}`)
  process.exitCode = 1
}
