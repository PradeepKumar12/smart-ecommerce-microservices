import { useCallback, useState } from 'react'
import { api, errorMessage } from '../shared/api'
import { money, SalesReport, State, Table, useResource } from '../shared/components'
import type { AdminUser, Order, Product } from '../shared/types'

export function AdminDashboard() {
  const load = useCallback(() => api.admin.sales(), [])
  const sales = useResource(load)
  return <section><h1>Admin dashboard</h1><State loading={sales.loading} error={sales.error}>{sales.data && <SalesReport sales={sales.data} />}</State></section>
}
export function AdminUsers({ role }: { role: 'ROLE_CUSTOMER' | 'ROLE_SELLER' }) {
  const [page, setPage] = useState(0)
  const load = useCallback(() => api.admin.users(page, role), [page, role])
  const users = useResource(load)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  async function change(user: AdminUser, action: 'enable' | 'disable' | 'suspend') {
    if (!window.confirm(`${action} ${user.email}?`)) return
    setBusy(true); setError(null)
    try { await api.admin.userStatus(user.id, action); users.reload() }
    catch (reason) { setError(errorMessage(reason)) } finally { setBusy(false) }
  }
  return <section><h1>{role === 'ROLE_CUSTOMER' ? 'Customers' : 'Sellers'}</h1>
    {error && <p role="alert">{error}</p>}<State loading={users.loading} error={users.error}>{users.data && <Table page={users.data} onPage={setPage} columns={[
      { title: 'Email', render: user => user.email },
      { title: 'Store', render: user => user.storeName ?? '-' },
      { title: 'Status', render: user => user.status },
      { title: 'Actions', render: user => <>{(['enable', 'disable', 'suspend'] as const).map(action => <button key={action} disabled={busy} onClick={() => void change(user, action)}>{action}</button>)}</> },
    ]} />}</State>
  </section>
}
export function AdminProducts() {
  const [page, setPage] = useState(0)
  const load = useCallback(() => api.products.admin(page), [page])
  const products = useResource(load)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  async function change(product: Product, action: 'disable' | 'delete') {
    if (!window.confirm(`${action} ${product.name}?`)) return
    setBusy(true); setError(null)
    try {
      if (action === 'disable') await api.products.disable(product.id)
      else await api.products.adminDelete(product.id)
      products.reload()
    } catch (reason) { setError(errorMessage(reason)) } finally { setBusy(false) }
  }
  return <section><h1>Products</h1>{error && <p role="alert">{error}</p>}<State loading={products.loading} error={products.error}>{products.data && <Table page={products.data} onPage={setPage} columns={[
    { title: 'Name', render: product => product.name }, { title: 'Seller', render: product => product.sellerId },
    { title: 'Price', render: product => money(product.price) }, { title: 'Status', render: product => product.status },
    { title: 'Actions', render: product => <><button disabled={busy} onClick={() => void change(product, 'disable')}>Disable</button><button disabled={busy} onClick={() => void change(product, 'delete')}>Delete</button></> },
  ]} />}</State></section>
}
export function AdminOrders() {
  const [page, setPage] = useState(0)
  const load = useCallback(() => api.admin.orders(page), [page])
  const orders = useResource(load)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  async function advance(order: Order, status: 'SHIPPED' | 'DELIVERED') {
    if (!window.confirm(`Mark order ${order.id} ${status}?`)) return
    setBusy(true); setError(null)
    try { await api.admin.orderStatus(order.id, status); orders.reload() }
    catch (reason) { setError(errorMessage(reason)) } finally { setBusy(false) }
  }
  return <section><h1>Orders</h1>{error && <p role="alert">{error}</p>}<State loading={orders.loading} error={orders.error}>{orders.data && <Table page={orders.data} onPage={setPage} columns={[
    { title: 'Order', render: order => order.id }, { title: 'Customer', render: order => order.customerId },
    { title: 'Total', render: order => money(order.totalAmount) }, { title: 'Paid', render: order => order.paid ? 'Yes' : 'No' },
    { title: 'Status', render: order => order.status },
    { title: 'Action', render: order => order.status === 'CONFIRMED' ? <button disabled={busy} onClick={() => void advance(order, 'SHIPPED')}>Mark shipped</button> : order.status === 'SHIPPED' ? <button disabled={busy} onClick={() => void advance(order, 'DELIVERED')}>Mark delivered</button> : '-' },
  ]} />}</State></section>
}
export function AdminInventory() {
  const [page, setPage] = useState(0)
  const load = useCallback(() => api.admin.inventory(page), [page])
  const data = useResource(load)
  return <section><h1>Inventory</h1><State loading={data.loading} error={data.error}>{data.data && <Table page={data.data} onPage={setPage} columns={[
    { title: 'Product', render: stock => stock.productId }, { title: 'Seller', render: stock => stock.sellerId }, { title: 'Available', render: stock => stock.availableQuantity },
  ]} />}</State></section>
}
export function AdminPayments() {
  const [page, setPage] = useState(0)
  const load = useCallback(() => api.admin.payments(page), [page])
  const data = useResource(load)
  return <section><h1>Payments</h1><State loading={data.loading} error={data.error}>{data.data && <Table page={data.data} onPage={setPage} columns={[
    { title: 'Payment', render: payment => payment.paymentId }, { title: 'Order', render: payment => payment.orderId },
    { title: 'Amount', render: payment => money(payment.amount) }, { title: 'Status', render: payment => payment.status },
  ]} />}</State></section>
}
export function AdminNotifications() {
  const [page, setPage] = useState(0)
  const load = useCallback(() => api.admin.notifications(page), [page])
  const data = useResource(load)
  return <section><h1>Notifications</h1><State loading={data.loading} error={data.error}>{data.data && <Table page={data.data} onPage={setPage} columns={[
    { title: 'Type', render: notification => notification.type }, { title: 'Recipient', render: notification => notification.recipient },
    { title: 'Subject', render: notification => notification.subject }, { title: 'Body', render: notification => notification.body },
  ]} />}</State></section>
}
