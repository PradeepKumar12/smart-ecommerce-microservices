import { useCallback, useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api, errorMessage } from '../shared/api'
import { useAuth } from '../shared/auth'
import { money, State, Table, useResource } from '../shared/components'
import type { CartItem, Product } from '../shared/types'

export function ProductsPage() {
  const [name, setName] = useState('')
  const [minPrice, setMinPrice] = useState('')
  const [maxPrice, setMaxPrice] = useState('')
  const [sort, setSort] = useState('createdAt,desc')
  const [query, setQuery] = useState({ name: '', minPrice: '', maxPrice: '', sort: 'createdAt,desc' })
  const [page, setPage] = useState(0)
  const load = useCallback(() => api.products.search({ ...query, minPrice: query.minPrice || undefined, maxPrice: query.maxPrice || undefined, page }), [query, page])
  const result = useResource(load)
  function search(event: FormEvent) { event.preventDefault(); setPage(0); setQuery({ name, minPrice, maxPrice, sort }) }
  return <section><h1>Products</h1>
    <form className="filters" onSubmit={search}>
      <label>Search <input value={name} onChange={event => setName(event.target.value)} /></label>
      <label>Minimum price <input type="number" min="0" step="0.01" value={minPrice} onChange={event => setMinPrice(event.target.value)} /></label>
      <label>Maximum price <input type="number" min="0" step="0.01" value={maxPrice} onChange={event => setMaxPrice(event.target.value)} /></label>
      <label>Sort <select value={sort} onChange={event => setSort(event.target.value)}>
        <option value="createdAt,desc">Newest</option><option value="name,asc">Name</option>
        <option value="price,asc">Price low to high</option><option value="price,desc">Price high to low</option>
      </select></label>
      <button>Search</button>
    </form>
    <State loading={result.loading} error={result.error}>{result.data && <Table page={result.data} onPage={setPage} columns={[
      { title: 'Product', render: product => <Link to={`/products/${product.id}`}>{product.name}</Link> },
      { title: 'Price', render: product => money(product.price) },
    ]} />}</State>
  </section>
}

export function ProductPage() {
  const { id = '' } = useParams()
  const load = useCallback(() => api.products.detail(id), [id])
  const product = useResource(load)
  const [quantity, setQuantity] = useState(1)
  const [message, setMessage] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const { user } = useAuth()
  async function add(event: FormEvent) {
    event.preventDefault(); setBusy(true); setError(null); setMessage('')
    try { await api.cart.add(id, quantity); setMessage('Added to your cart.') }
    catch (reason) { setError(errorMessage(reason)) } finally { setBusy(false) }
  }
  return <State loading={product.loading} error={product.error}>{product.data && <section>
    <h1>{product.data.name}</h1><p>{product.data.description || 'No description provided.'}</p><p>{money(product.data.price)}</p>
    {user?.role === 'ROLE_CUSTOMER' ? <form onSubmit={add}>
      <label>Quantity <input type="number" min={1} max={10000} required value={quantity} onChange={event => setQuantity(Number(event.target.value))} /></label>
      <button disabled={busy}>Add to cart</button>
    </form> : !user ? <Link to="/login">Sign in to add to cart</Link> : null}
    {message && <p role="status">{message}</p>}{error && <p role="alert">{error}</p>}
  </section>}</State>
}

interface CartRow extends CartItem { product: Product | null; productError: string | null }
export function CartPage() {
  const navigate = useNavigate()
  const load = useCallback(async (): Promise<CartRow[]> => {
    const items = await api.cart.list()
    return Promise.all(items.map(async item => {
      try { return { ...item, product: await api.products.detail(item.productId), productError: null } }
      catch (reason) { return { ...item, product: null, productError: errorMessage(reason) } }
    }))
  }, [])
  const cart = useResource(load)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  async function action(run: () => Promise<unknown>) {
    setBusy(true); setError(null)
    try { await run(); cart.reload() }
    catch (reason) { setError(errorMessage(reason)) } finally { setBusy(false) }
  }
  async function checkout() {
    setBusy(true); setError(null)
    try { const order = await api.cart.checkout(); navigate(`/orders/${order.id}`) }
    catch (reason) { setError(errorMessage(reason)) } finally { setBusy(false) }
  }
  return <section><h1>Cart</h1><State loading={cart.loading} error={cart.error}>
    {cart.data?.length === 0 && <p>Your cart is empty.</p>}
    {cart.data?.map(item => <article key={item.productId}>
      <h2>{item.product?.name ?? item.productId}</h2>
      {item.product ? <p>{money(item.product.price)} each</p> : <p role="alert">Product unavailable: {item.productError}</p>}
      <form onSubmit={event => { event.preventDefault(); const form = new FormData(event.currentTarget); void action(() => api.cart.update(item.productId, Number(form.get('quantity')))) }}>
        <label>Quantity <input name="quantity" type="number" min={1} max={10000} required defaultValue={item.quantity} /></label>
        <button disabled={busy}>Update</button>
        <button type="button" disabled={busy} onClick={() => void action(() => api.cart.remove(item.productId))}>Remove</button>
      </form>
    </article>)}
    {Boolean(cart.data?.length) && <><p>Checkout creates an order; payment is available after stock reservation.</p>
      <button disabled={busy} onClick={() => void checkout()}>Checkout</button></>}
  </State>{error && <p role="alert">{error}</p>}</section>
}

export function OrdersPage() {
  const [page, setPage] = useState(0)
  const load = useCallback(() => api.orders.list(page), [page])
  const orders = useResource(load)
  return <section><h1>Order history</h1><State loading={orders.loading} error={orders.error}>{orders.data && <Table page={orders.data} onPage={setPage} columns={[
    { title: 'Order', render: order => <Link to={`/orders/${order.id}`}>{order.id}</Link> },
    { title: 'Status', render: order => order.status },
    { title: 'Paid', render: order => order.paid ? 'Yes' : 'No' },
    { title: 'Total', render: order => money(order.totalAmount) },
    { title: 'Created', render: order => new Date(order.createdAt).toLocaleString() },
  ]} />}</State></section>
}

export function OrderPage() {
  const { id = '' } = useParams()
  const load = useCallback(() => api.orders.detail(id), [id])
  const order = useResource(load)
  const [error, setError] = useState<string | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  async function action(type: 'pay' | 'cancel') {
    setBusy(true); setError(null); setMessage(null)
    try {
      if (type === 'cancel') { await api.orders.cancel(id); setMessage('Cancellation requested.') }
      else {
        const keyName = `payment-key:${id}`
        const key = sessionStorage.getItem(keyName) ?? crypto.randomUUID()
        sessionStorage.setItem(keyName, key)
        const payment = await api.orders.pay(id, key)
        setMessage(`Simulated payment: ${payment.status}${payment.failureReason ? ` (${payment.failureReason})` : ''}. Refresh the order to track its status.`)
      }
      order.reload()
    } catch (reason) { setError(errorMessage(reason)) } finally { setBusy(false) }
  }
  return <section><h1>Order tracking</h1><State loading={order.loading} error={order.error}>{order.data && <>
    <p>Order: {order.data.id}</p><p>Status: {order.data.status} | Paid: {order.data.paid ? 'Yes' : 'No'}</p>
    <p>Total: {money(order.data.totalAmount)} | Refunded: {money(order.data.refundedAmount)}</p>
    <ul>{order.data.items.map(item => <li key={item.productId}>{item.productName}: {item.quantity} x {money(item.unitPrice)} = {money(item.lineTotal)}</li>)}</ul>
    <button onClick={order.reload}>Refresh status</button>
    {order.data.status === 'PENDING' && !order.data.paid && <><p>Payment requires stock reservation; if it is not ready, refresh and try again.</p><button disabled={busy} onClick={() => void action('pay')}>Simulate payment</button></>}
    {['PENDING', 'CONFIRMED'].includes(order.data.status) && <button disabled={busy} onClick={() => void action('cancel')}>Cancel order</button>}
  </>}</State>{message && <p role="status">{message}</p>}{error && <p role="alert">{error}</p>}</section>
}

export function ProfilePage() {
  const { user } = useAuth()
  return <section><h1>Profile</h1><p>Email: {user?.email}</p><p>Role: {user?.role}</p>{user?.storeName && <p>Store: {user.storeName}</p>}<p>Profile editing is not currently supported.</p></section>
}
