import { useCallback, useState } from 'react'
import type { FormEvent } from 'react'
import { api, errorMessage } from '../shared/api'
import { isSafeMoney, money, SalesReport, State, Table, useResource } from '../shared/components'
import type { Product, ProductInput, Stock } from '../shared/types'

export function SellerDashboard() {
  const load = useCallback(() => api.seller.dashboard(), [])
  const dashboard = useResource(load)
  return <section><h1>Seller dashboard</h1><State loading={dashboard.loading} error={dashboard.error}>{dashboard.data && <>
    <p>Products with stock records: {dashboard.data.stock.length} | Low-stock alerts: {dashboard.data.lowStock.length}</p>
    <h2>Sales</h2><SalesReport sales={dashboard.data.sales} />
    <h2>Low stock</h2><StockList stock={dashboard.data.lowStock} />
  </>}</State></section>
}

export function SellerProducts() {
  const [page, setPage] = useState(0)
  const load = useCallback(() => api.products.own(page), [page])
  const products = useResource(load)
  const [editing, setEditing] = useState<Product | null>(null)
  const [name, setName] = useState('')
  const [description, setDescription] = useState('')
  const [price, setPrice] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  function reset() { setEditing(null); setName(''); setDescription(''); setPrice('') }
  function edit(product: Product) {
    setEditing(product); setName(product.name); setDescription(product.description ?? ''); setPrice(String(product.price))
  }
  async function submit(event: FormEvent) {
    event.preventDefault(); setBusy(true); setError(null)
    const input: ProductInput = { name, description, price }
    try {
      if (editing) await api.products.update(editing.id, input)
      else await api.products.create(input)
      reset(); products.reload()
    } catch (reason) { setError(errorMessage(reason)) } finally { setBusy(false) }
  }
  async function remove(product: Product) {
    if (!window.confirm(`Delete ${product.name}?`)) return
    setBusy(true); setError(null)
    try { await api.products.delete(product.id); products.reload() }
    catch (reason) { setError(errorMessage(reason)) } finally { setBusy(false) }
  }
  return <section><h1>My products</h1><h2>{editing ? 'Edit product' : 'Add product'}</h2>
    <form onSubmit={submit}>
      <label>Name <input required maxLength={150} value={name} onChange={event => setName(event.target.value)} /></label>
      <label>Description <textarea maxLength={2000} value={description} onChange={event => setDescription(event.target.value)} /></label>
      <label>Price <input type="number" min="0.01" max="35184372088831.99" step="0.01" required value={price} onChange={event => setPrice(event.target.value)} /></label>
      <button disabled={busy}>{editing ? 'Save changes' : 'Create product'}</button>
      {editing && <button type="button" onClick={reset}>Cancel edit</button>}
    </form>
    {error && <p role="alert">{error}</p>}
    <State loading={products.loading} error={products.error}>{products.data && <Table page={products.data} onPage={setPage} columns={[
      { title: 'Product', render: product => product.name },
      { title: 'Price', render: product => money(product.price) },
      { title: 'Status', render: product => product.status },
      { title: 'Actions', render: product => <><button disabled={busy || !isSafeMoney(product.price)} onClick={() => edit(product)}>Edit</button>{!isSafeMoney(product.price) && <span> Price exceeds safe editing precision. </span>}<button disabled={busy} onClick={() => void remove(product)}>Delete</button></> },
    ]} />}</State>
  </section>
}

function StockList({ stock }: { stock: Stock[] }) {
  return stock.length ? <ul>{stock.map(row => <li key={row.productId}>{row.productId}: {row.availableQuantity} available</li>)}</ul> : <p>No stock records.</p>
}
export function SellerInventory() {
  const load = useCallback(async () => {
    const [stock, low] = await Promise.all([api.seller.stock(), api.seller.lowStock()])
    return { stock, low }
  }, [])
  const data = useResource(load)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  async function update(event: FormEvent<HTMLFormElement>, productId: string) {
    event.preventDefault(); const quantity = Number(new FormData(event.currentTarget).get('quantity'))
    setBusy(true); setError(null)
    try { await api.seller.setStock(productId, quantity); data.reload() }
    catch (reason) { setError(errorMessage(reason)) } finally { setBusy(false) }
  }
  return <section><h1>Inventory</h1><State loading={data.loading} error={data.error}>{data.data && <>
    <h2>Low-stock alerts</h2><StockList stock={data.data.low} />
    <h2>Stock</h2>{data.data.stock.length === 0 && <p>No stock records yet.</p>}
    {data.data.stock.map(row => <form key={row.productId} onSubmit={event => void update(event, row.productId)}>
      <label>{row.productId} available <input name="quantity" type="number" min={0} required defaultValue={row.availableQuantity} /></label>
      <button disabled={busy}>Update stock</button>
    </form>)}
  </>}</State>{error && <p role="alert">{error}</p>}</section>
}
export function SellerOrders() {
  const [page, setPage] = useState(0)
  const load = useCallback(() => api.seller.orders(page), [page])
  const orders = useResource(load)
  return <section><h1>Seller orders</h1><State loading={orders.loading} error={orders.error}>{orders.data && <Table page={orders.data} onPage={setPage} columns={[
    { title: 'Order', render: order => order.id },
    { title: 'Status', render: order => order.status },
    { title: 'Items', render: order => order.items.map(item => `${item.productName} (${item.quantity})`).join(', ') },
    { title: 'Created', render: order => new Date(order.createdAt).toLocaleString() },
  ]} />}</State></section>
}
export function SellerSales() {
  const load = useCallback(() => api.seller.sales(), [])
  const sales = useResource(load)
  return <section><h1>Sales and revenue</h1><State loading={sales.loading} error={sales.error}>{sales.data && <SalesReport sales={sales.data} />}</State></section>
}
