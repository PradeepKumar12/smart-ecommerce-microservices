import { createHmac, randomUUID } from 'node:crypto'
import { spawn } from 'node:child_process'
import { createWriteStream, mkdirSync, readFileSync } from 'node:fs'
import { once } from 'node:events'
import { dirname, resolve } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'
import { fileURLToPath } from 'node:url'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const artifacts = resolve(root, '.github', 'integration-tests', 'logs')
mkdirSync(artifacts, { recursive: true })
const services = new Map()
const localJwtSecret = 'phase-12-test-secret-not-for-production-2026'
const adminPassword = 'Phase12TestAdmin-NotForProduction!'
const mysqlEnv = readLocalEnv(resolve(root, '.env'))
const mysqlPort = process.env.MYSQL_HOST_PORT || mysqlEnv.MYSQL_HOST_PORT || '3306'
const kafkaPort = process.env.KAFKA_HOST_PORT || mysqlEnv.KAFKA_HOST_PORT || '9092'
const kafka = `127.0.0.1:${kafkaPort}`
const dbUrl = name => `jdbc:mysql://127.0.0.1:${mysqlPort}/${name}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC`

function readLocalEnv(path) {
  try {
    return Object.fromEntries(readFileSync(path, 'utf8').split(/\r?\n/)
      .map(line => line.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$/))
      .filter(Boolean)
      .map(([, key, value]) => [key, value.replace(/^(['"])(.*)\1$/, '$2')]))
  } catch (error) {
    if (error.code === 'ENOENT') return {}
    throw error
  }
}

function run(command, args, options = {}) {
  return new Promise((resolvePromise, reject) => {
    const child = spawn(command, args, { cwd: root, stdio: 'inherit', ...options })
    child.once('error', reject)
    child.once('exit', (code, signal) => code === 0
      ? resolvePromise()
      : reject(new Error(`${command} exited with ${code ?? signal}`)))
  })
}

async function composeHealthy(service) {
  const { stdout } = await capture('docker', ['compose', 'ps', '-q', service])
  const id = stdout.trim()
  if (!id) throw new Error(`Docker Compose did not create ${service}.`)
  const deadline = Date.now() + 120_000
  while (Date.now() < deadline) {
    const result = await capture('docker', ['inspect', '--format={{.State.Health.Status}}', id])
    if (result.stdout.trim() === 'healthy') return
    await delay(1000)
  }
  throw new Error(`Docker Compose ${service} did not become healthy.`)
}

async function ensureDatabases(password) {
  const databases = [
    'auth_user_db', 'product_db', 'inventory_db', 'order_db', 'payment_db', 'notification_db',
  ]
  const sql = databases.map(name => `CREATE DATABASE IF NOT EXISTS ${name} CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;`).join(' ')
  await run('docker', [
    'compose', 'exec', '-T', '-e', `MYSQL_PWD=${password}`, 'mysql', 'mysql', '-uroot', '-e', sql,
  ])
}

function capture(command, args) {
  return new Promise((resolvePromise, reject) => {
    const child = spawn(command, args, { cwd: root, stdio: ['ignore', 'pipe', 'pipe'] })
    let stdout = ''
    let stderr = ''
    child.stdout.setEncoding('utf8').on('data', chunk => { stdout += chunk })
    child.stderr.setEncoding('utf8').on('data', chunk => { stderr += chunk })
    child.once('error', reject)
    child.once('exit', code => code === 0
      ? resolvePromise({ stdout, stderr })
      : reject(new Error(`${command} failed: ${stderr || stdout}`)))
  })
}

async function freePort() {
  const server = await import('node:net').then(({ createServer }) => createServer())
  server.listen(0, '127.0.0.1')
  await once(server, 'listening')
  const { port } = server.address()
  await new Promise((resolvePromise, reject) => server.close(error => error ? reject(error) : resolvePromise()))
  return port
}

function startService(name, artifact, variables) {
  const jar = resolve(root, 'services', name, 'target', artifact)
  const log = createWriteStream(resolve(artifacts, `${name}.log`), { flags: 'w' })
  const child = spawn('java', ['-jar', jar], {
    cwd: root,
    env: { ...process.env, ...variables },
    stdio: ['ignore', 'pipe', 'pipe'],
  })
  child.stdout.pipe(log)
  child.stderr.pipe(log)
  child.once('error', error => log.write(`\nProcess error: ${error.message}\n`))
  services.set(name, { child, log, variables, artifact })
  return child
}

async function stopService(name) {
  const item = services.get(name)
  if (!item) return
  if (item.child.exitCode !== null) {
    item.log.end()
    services.delete(name)
    return
  }
  const exited = once(item.child, 'exit')
  item.child.kill()
  await Promise.race([exited, delay(10_000).then(() => { throw new Error(`${name} did not stop.`) })])
  item.log.end()
  services.delete(name)
}

async function waitFor(description, probe, timeout = 45_000) {
  const deadline = Date.now() + timeout
  let last
  while (Date.now() < deadline) {
    try {
      const value = await probe()
      if (value) return value
    } catch (error) {
      last = error
    }
    await delay(400)
  }
  throw new Error(`Timed out waiting for ${description}.${last ? ` Last error: ${last.message}` : ''}`)
}

async function http(path, { port = ports.gateway, method = 'GET', token, body, headers = {} } = {}) {
  const response = await fetch(`http://127.0.0.1:${port}${path}`, {
    method,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
      ...headers,
    },
    body: body === undefined ? undefined : JSON.stringify(body),
    signal: AbortSignal.timeout(10_000),
  })
  const text = await response.text()
  let data
  try { data = text ? JSON.parse(text) : null } catch { data = text }
  return { status: response.status, data }
}

function assertStatus(response, expected, description) {
  if (response.status !== expected) {
    throw new Error(`${description}: expected HTTP ${expected}, got ${response.status}: ${JSON.stringify(response.data)}`)
  }
  return response.data
}

function expiredToken() {
  const encode = value => Buffer.from(JSON.stringify(value)).toString('base64url')
  const input = `${encode({ alg: 'HS256', typ: 'JWT' })}.${encode({
    sub: randomUUID(), role: 'ROLE_ADMIN', iat: 1, exp: 2,
  })}`
  return `${input}.${createHmac('sha256', localJwtSecret).update(input).digest('base64url')}`
}

async function registerSeller(name) {
  const email = `phase12-${name}-${randomUUID()}@example.test`
  const response = await http('/api/auth/register/seller', {
    method: 'POST', body: { email, password: 'SellerTestPassword123', storeName: `Test ${name}` },
  })
  const data = assertStatus(response, 201, 'Seller registration')
  return { ...data, email }
}

async function registerCustomer() {
  const email = `phase12-customer-${randomUUID()}@example.test`
  const registered = assertStatus(await http('/api/auth/register', {
    method: 'POST', body: { email, password: 'CustomerTestPassword123' },
  }), 201, 'Customer registration')
  const login = assertStatus(await http('/api/auth/login', {
    method: 'POST', body: { email, password: 'CustomerTestPassword123' },
  }), 200, 'Customer login')
  if (login.user.id !== registered.user.id) throw new Error('Login returned a different customer identity.')
  return login
}

async function createProduct(seller, name, price) {
  return assertStatus(await http('/api/products', {
    method: 'POST',
    token: seller.token,
    body: { name, description: 'Phase 12 integration fixture', price: price.toFixed(2) },
  }), 201, `Create product ${name}`)
}

async function waitForStock(seller, productId) {
  return waitFor(`inventory row for product ${productId}`, async () => {
    const result = await http(`/api/seller/stock/${encodeURIComponent(productId)}`, { token: seller.token })
    return result.status === 200 ? result.data : false
  })
}

async function setStock(seller, productId, quantity) {
  assertStatus(await http(`/api/seller/stock/${encodeURIComponent(productId)}`, {
    method: 'PUT', token: seller.token, body: { availableQuantity: quantity },
  }), 200, `Set stock for ${productId}`)
}

async function checkout(customer, productId, quantity = 1) {
  assertStatus(await http('/api/cart/items', {
    method: 'POST', token: customer.token, body: { productId, quantity },
  }), 201, 'Add cart item')
  return assertStatus(await http('/api/orders/checkout', { method: 'POST', token: customer.token }), 201, 'Checkout')
}

async function initiatePayment(customer, orderId, key) {
  return waitFor(`payment readiness for order ${orderId}`, async () => {
    const response = await http(`/api/payments/orders/${encodeURIComponent(orderId)}`, {
      method: 'POST', token: customer.token, headers: { 'Idempotency-Key': key },
    })
    if (response.status === 409) return false
    if (response.status !== 201) throw new Error(`Payment initiation failed: ${response.status} ${JSON.stringify(response.data)}`)
    return response.data
  })
}

async function waitForOrder(customer, orderId, predicate, description) {
  return waitFor(description, async () => {
    const response = await http(`/api/orders/${encodeURIComponent(orderId)}`, { token: customer.token })
    if (response.status !== 200) return false
    return predicate(response.data) ? response.data : false
  })
}

async function awaitNotification(admin, recipient, orderId) {
  return waitFor(`notification for order ${orderId}`, async () => {
    const response = await http(`/api/admin/notifications?page=0&size=100&recipient=${encodeURIComponent(recipient)}`, { token: admin.token })
    if (response.status !== 200) return false
    return response.data.content.find(item => item.relatedId === orderId) || false
  })
}

const ports = {}
const configs = {}

async function configureAndStart() {
  const names = ['auth-user-service', 'product-service', 'inventory-service', 'order-service', 'payment-service', 'notification-service', 'api-gateway']
  for (const name of names) ports[name] = await freePort()
  ports.gateway = ports['api-gateway']
  const common = {
    JWT_SECRET: localJwtSecret,
    KAFKA_BOOTSTRAP_SERVERS: kafka,
    MYSQL_ROOT_PASSWORD: process.env.MYSQL_ROOT_PASSWORD || mysqlEnv.MYSQL_ROOT_PASSWORD || 'change-me',
  }
  const dbConfig = (dbName, urlVariable, userVariable, passwordVariable) => ({
    [urlVariable]: dbUrl(dbName),
    [userVariable]: 'root',
    [passwordVariable]: common.MYSQL_ROOT_PASSWORD,
  })
  configs['auth-user-service'] = {
    ...common, AUTH_USER_SERVICE_PORT: String(ports['auth-user-service']),
    ...dbConfig('auth_user_db', 'AUTH_DB_URL', 'AUTH_DB_USERNAME', 'AUTH_DB_PASSWORD'),
    ADMIN_EMAIL: `phase12-admin-${randomUUID()}@example.test`, ADMIN_PASSWORD: adminPassword,
  }
  configs['product-service'] = {
    ...common, PRODUCT_SERVICE_PORT: String(ports['product-service']),
    ...dbConfig('product_db', 'PRODUCT_DB_URL', 'PRODUCT_DB_USERNAME', 'PRODUCT_DB_PASSWORD'),
  }
  configs['inventory-service'] = {
    ...common, INVENTORY_SERVICE_PORT: String(ports['inventory-service']),
    ...dbConfig('inventory_db', 'INVENTORY_DB_URL', 'INVENTORY_DB_USERNAME', 'INVENTORY_DB_PASSWORD'),
  }
  configs['order-service'] = {
    ...common, ORDER_SERVICE_PORT: String(ports['order-service']),
    ...dbConfig('order_db', 'ORDER_DB_URL', 'ORDER_DB_USERNAME', 'ORDER_DB_PASSWORD'),
    ORDER_PRODUCT_API_URL: `http://127.0.0.1:${ports.gateway}`,
    ORDER_INVENTORY_GATEWAY_URL: `http://127.0.0.1:${ports.gateway}`,
  }
  configs['payment-service'] = {
    ...common, PAYMENT_SERVICE_PORT: String(ports['payment-service']),
    ...dbConfig('payment_db', 'PAYMENT_DB_URL', 'PAYMENT_DB_USERNAME', 'PAYMENT_DB_PASSWORD'),
    PAYMENT_SIMULATION_FAIL_KEY_PREFIX: 'fail-',
  }
  configs['notification-service'] = {
    ...common, NOTIFICATION_SERVICE_PORT: String(ports['notification-service']),
    ...dbConfig('notification_db', 'NOTIFICATION_DB_URL', 'NOTIFICATION_DB_USERNAME', 'NOTIFICATION_DB_PASSWORD'),
  }
  configs['api-gateway'] = {
    ...common, SERVER_PORT: String(ports.gateway),
    AUTH_SERVICE_URL: `http://127.0.0.1:${ports['auth-user-service']}`,
    PRODUCT_SERVICE_URL: `http://127.0.0.1:${ports['product-service']}`,
    INVENTORY_SERVICE_URL: `http://127.0.0.1:${ports['inventory-service']}`,
    ORDER_SERVICE_URL: `http://127.0.0.1:${ports['order-service']}`,
    PAYMENT_SERVICE_URL: `http://127.0.0.1:${ports['payment-service']}`,
    NOTIFICATION_SERVICE_URL: `http://127.0.0.1:${ports['notification-service']}`,
  }
  const artifactsByService = [
    ['auth-user-service', 'auth-user-service-0.1.0-SNAPSHOT.jar'],
    ['product-service', 'product-service-0.1.0-SNAPSHOT.jar'],
    ['inventory-service', 'inventory-service-0.1.0-SNAPSHOT.jar'],
    ['order-service', 'order-service-0.1.0-SNAPSHOT.jar'],
    ['payment-service', 'payment-service-0.1.0-SNAPSHOT.jar'],
    ['notification-service', 'notification-service-0.1.0-SNAPSHOT.jar'],
    ['api-gateway', 'api-gateway-0.1.0-SNAPSHOT.jar'],
  ]
  for (const [name, artifact] of artifactsByService) {
    startService(name, artifact, configs[name])
    console.log(`Started ${name}`)
    await waitFor(`${name} health`, async () => {
      try {
        const response = await fetch(`http://127.0.0.1:${ports[name]}/actuator/health`, { signal: AbortSignal.timeout(2000) })
        if (!response.ok) return false
        const body = await response.json()
        return body.status === 'UP'
      } catch { return false }
    }, 120_000)
  }
}

async function runScenarios() {
  const adminEmail = configs['auth-user-service'].ADMIN_EMAIL
  const admin = await waitFor('seeded admin account', async () => {
    const result = await http('/api/auth/login', {
      method: 'POST', body: { email: adminEmail, password: adminPassword },
    })
    return result.status === 200 ? result.data : false
  })
  const seller = await registerSeller('owner')
  const outsiderSeller = await registerSeller('outsider')
  const customer = await registerCustomer()
  const product = await createProduct(seller, 'Paid refund release fixture', 12.50)
  await waitForStock(seller, product.id)
  await setStock(seller, product.id, 3)

  assertStatus(await http('/api/admin/users', { token: customer.token }), 403, 'Customer denied admin API')
  assertStatus(await http('/api/seller/stock', { token: customer.token }), 403, 'Customer denied seller API')
  assertStatus(await http('/api/seller/products', { token: customer.token }), 403, 'Customer denied seller product API')
  assertStatus(await http('/api/admin/notifications', { token: seller.token }), 403, 'Seller denied admin notifications')
  assertStatus(await http('/api/cart', { token: seller.token }), 403, 'Seller denied customer cart API')
  assertStatus(await http(`/api/payments/orders/${randomUUID()}`, {
    method: 'POST', token: seller.token, headers: { 'Idempotency-Key': `role-${randomUUID()}` },
  }), 403, 'Seller denied customer payment API')
  assertStatus(await http('/api/admin/sales', { token: admin.token }), 200, 'Admin can read platform reports')
  assertStatus(await http('/api/seller/stock', { token: admin.token }), 403, 'Admin cannot use seller-only stock API')
  assertStatus(await http('/api/admin/users', { token: expiredToken() }), 401, 'Expired JWT rejected')
  assertStatus(await http(`/api/products/${encodeURIComponent(product.id)}`, {
    method: 'PUT', token: outsiderSeller.token, body: { name: 'Unauthorized update', description: '', price: '1.00' },
  }), 404, 'Seller cannot update another seller product')

  const order = await checkout(customer, product.id, 2)
  assertStatus(await http('/api/orders/checkout', { method: 'POST', token: customer.token }), 409, 'Empty cart checkout rejected')
  assertStatus(await http(`/api/admin/orders/${encodeURIComponent(order.id)}/status`, {
    method: 'PATCH', token: admin.token, body: { status: 'DELIVERED' },
  }), 409, 'Invalid order transition rejected')
  const paymentKey = `phase12-${randomUUID()}`
  const payment = await initiatePayment(customer, order.id, paymentKey)
  if (payment.status !== 'SUCCESS') throw new Error(`Expected simulated payment success; received ${payment.status}.`)
  const replay = assertStatus(await http(`/api/payments/orders/${encodeURIComponent(order.id)}`, {
    method: 'POST', token: customer.token, headers: { 'Idempotency-Key': paymentKey },
  }), 201, 'Duplicate payment idempotency replay')
  if (replay.paymentId !== payment.paymentId) throw new Error('Idempotency replay created a different payment.')
  await waitForOrder(customer, order.id, value => value.status === 'CONFIRMED', 'order confirmation after payment')
  await awaitNotification(admin, customer.user.id, order.id)

  const initialSales = assertStatus(await http('/api/seller/sales', { token: seller.token }), 200, 'Seller sales report')
  if (initialSales.gross !== order.totalAmount || initialSales.netRevenue !== order.totalAmount) {
    throw new Error(`Seller revenue does not match paid order amount: ${JSON.stringify(initialSales)}`)
  }
  const paymentPage = assertStatus(await http(`/api/admin/payments?page=0&size=100&orderId=${encodeURIComponent(order.id)}`, {
    token: admin.token,
  }), 200, 'Admin payment reconciliation')
  const recordedPayment = paymentPage.content.find(item => item.paymentId === payment.paymentId)
  if (!recordedPayment || recordedPayment.amount !== order.totalAmount) {
    throw new Error('Payment ledger amount does not match the confirmed order.')
  }
  const refundKey = `phase12-refund-${randomUUID()}`
  const refundPath = `/api/admin/payments/${encodeURIComponent(payment.paymentId)}/refund`
  const refundBody = { reason: 'Phase 12 integration refund' }
  const refunded = assertStatus(await http(refundPath, {
    method: 'POST', token: admin.token, headers: { 'Idempotency-Key': refundKey }, body: refundBody,
  }), 200, 'Admin refund')
  const refundReplay = assertStatus(await http(refundPath, {
    method: 'POST', token: admin.token, headers: { 'Idempotency-Key': refundKey }, body: refundBody,
  }), 200, 'Duplicate refund idempotency replay')
  if (refundReplay.paymentId !== refunded.paymentId) throw new Error('Refund replay changed payment identity.')
  await waitFor('exactly-once seller refund allocation', async () => {
    const response = await http('/api/seller/sales', { token: seller.token })
    return response.status === 200 && response.data.refunds === order.totalAmount && response.data.netRevenue === 0
  })
  assertStatus(await http(`/api/orders/${encodeURIComponent(order.id)}/cancel`, {
    method: 'POST', token: customer.token,
  }), 200, 'Cancel refunded order')
  await waitFor('stock release after cancellation', async () => {
    const response = await http(`/api/seller/stock/${encodeURIComponent(product.id)}`, { token: seller.token })
    return response.status === 200 && response.data.availableQuantity === 3
  })

  await setStock(seller, product.id, 1)
  const failedOrder = await checkout(customer, product.id, 1)
  const failedPayment = await initiatePayment(customer, failedOrder.id, `fail-phase12-${randomUUID()}`)
  if (failedPayment.status !== 'FAILED') throw new Error(`Expected simulated failure; received ${failedPayment.status}.`)
  await waitForOrder(customer, failedOrder.id, value => value.status === 'CANCELLED', 'saga cancellation after failed payment')
  await waitFor('stock release after payment failure', async () => {
    const response = await http(`/api/seller/stock/${encodeURIComponent(product.id)}`, { token: seller.token })
    return response.status === 200 && response.data.availableQuantity === 1
  })

  const lastUnit = await createProduct(seller, 'Concurrent last-unit fixture', 4.25)
  await waitForStock(seller, lastUnit.id)
  await setStock(seller, lastUnit.id, 1)
  const secondBuyer = await registerCustomer()
  const competingOrders = await Promise.all([
    checkout(customer, lastUnit.id),
    checkout(secondBuyer, lastUnit.id),
  ])
  const finalOrders = await waitFor('one winner and one rejected last-unit order', async () => {
    const values = await Promise.all(competingOrders.map(async (entry, index) => {
      const buyer = index === 0 ? customer : secondBuyer
      const response = await http(`/api/orders/${encodeURIComponent(entry.id)}`, { token: buyer.token })
      return response.status === 200 ? response.data : null
    }))
    if (values.some(value => value === null)) return false
    const statuses = values.map(value => value.status)
    return statuses.filter(value => value === 'PENDING').length === 1
      && statuses.filter(value => value === 'CANCELLED').length === 1 ? values : false
  })
  const statuses = finalOrders.map(entry => entry.status)
  if (statuses.filter(value => value === 'PENDING').length !== 1 || statuses.filter(value => value === 'CANCELLED').length !== 1) {
    throw new Error(`Concurrent last-unit purchase was not serialized: ${statuses.join(', ')}`)
  }

  await stopService('notification-service')
  const outageBuyer = await registerCustomer()
  const outageOrder = await checkout(outageBuyer, product.id)
  await waitForOrder(outageBuyer, outageOrder.id, value => value.status === 'PENDING', 'checkout while notification service is stopped')
  await waitFor('inventory reservation while notification service is stopped', async () => {
    const response = await http(`/api/seller/stock/${encodeURIComponent(product.id)}`, { token: seller.token })
    return response.status === 200 && response.data.availableQuantity === 0
  })
  startService('notification-service', 'notification-service-0.1.0-SNAPSHOT.jar', configs['notification-service'])
  await waitFor('notification service restart', async () => {
    try {
      const response = await fetch(`http://127.0.0.1:${ports['notification-service']}/actuator/health`, { signal: AbortSignal.timeout(2000) })
      return response.ok && (await response.json()).status === 'UP'
    } catch { return false }
  }, 120_000)
  await awaitNotification(admin, outageBuyer.user.id, outageOrder.id)
  console.log('Passed: customer/seller/admin APIs, checkout/payment, refunds, inventory saga, notification outage, concurrency and negative cases.')
}

try {
  const rootPassword = process.env.MYSQL_ROOT_PASSWORD || mysqlEnv.MYSQL_ROOT_PASSWORD || 'change-me'
  process.env.MYSQL_ROOT_PASSWORD = rootPassword
  process.env.MYSQL_HOST_PORT = mysqlPort
  process.env.KAFKA_HOST_PORT = kafkaPort
  console.log('Starting project MySQL and Kafka containers (persistent volumes are preserved).')
  await run('docker', ['compose', 'up', '-d', 'mysql', 'kafka'])
  await Promise.all([composeHealthy('mysql'), composeHealthy('kafka')])
  await ensureDatabases(rootPassword)
  await configureAndStart()
  await runScenarios()
} catch (error) {
  console.error(error)
  process.exitCode = 1
} finally {
  for (const name of [...services.keys()].reverse()) {
    try { await stopService(name) } catch (error) { console.error(error); process.exitCode = 1 }
  }
}
