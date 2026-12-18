import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { AxiosError, AxiosHeaders } from 'axios'
import { AdminOrders } from './admin/AdminPages'
import { CartPage, OrderPage } from './customer/CustomerPages'
import { SellerInventory } from './seller/SellerPages'
import { api, client, session } from './shared/api'
import { AuthProvider, ProtectedRoute } from './shared/auth'
import { AuthPage } from './shared/AuthPages'
import { money, Table } from './shared/components'
import type { User } from './shared/types'

beforeEach(() => sessionStorage.clear())
afterEach(() => { cleanup(); vi.restoreAllMocks() })

function authenticatedAs(role: User['role']) {
  session.setToken('test-token')
  vi.spyOn(api.auth, 'me').mockResolvedValue({ id: '1', email: 'test@example.com', role, storeName: null })
}
describe('protected routes', () => {
  it('redirects signed-out visitors', async () => {
    render(<MemoryRouter initialEntries={['/private']}><AuthProvider>
      <Routes><Route path="/login" element={<p>Login page</p>} /><Route path="/private" element={<ProtectedRoute roles={['ROLE_ADMIN']}><p>Secret</p></ProtectedRoute>} /></Routes>
    </AuthProvider></MemoryRouter>)
    expect(await screen.findByText('Login page')).toBeInTheDocument()
  })
  describe('session expiry', () => {
    it('clears the token and redirects on an authenticated 401', async () => {
      const originalAdapter = client.defaults.adapter
      client.defaults.adapter = async config => {
        throw new AxiosError('Unauthorized', 'ERR_BAD_REQUEST', config, undefined, {
          data: {}, status: 401, statusText: 'Unauthorized', headers: new AxiosHeaders(), config,
        })
      }
      try {
        session.setToken('test-token')
        render(<MemoryRouter initialEntries={['/private']}><AuthProvider><Routes>
          <Route path="/login" element={<p>Session expired login</p>} />
          <Route path="/private" element={<p>Private</p>} />
        </Routes></AuthProvider></MemoryRouter>)
        expect(await screen.findByText('Session expired login')).toBeInTheDocument()
        expect(session.getToken()).toBeNull()
      } finally { client.defaults.adapter = originalAdapter }
    })
  })
  it('denies the wrong role', async () => {
    authenticatedAs('ROLE_CUSTOMER')
    render(<MemoryRouter initialEntries={['/private']}><AuthProvider><Routes><Route path="/private" element={<ProtectedRoute roles={['ROLE_ADMIN']}><p>Secret</p></ProtectedRoute>} /></Routes></AuthProvider></MemoryRouter>)
    expect(await screen.findByRole('alert')).toHaveTextContent('do not have access')
    expect(screen.queryByText('Secret')).not.toBeInTheDocument()
  })
  it('allows the required role', async () => {
    authenticatedAs('ROLE_ADMIN')
    render(<MemoryRouter initialEntries={['/private']}><AuthProvider><Routes><Route path="/private" element={<ProtectedRoute roles={['ROLE_ADMIN']}><p>Admin content</p></ProtectedRoute>} /></Routes></AuthProvider></MemoryRouter>)
    expect(await screen.findByText('Admin content')).toBeInTheDocument()
  })
})
describe('seller registration', () => {
  it('requires a store name', async () => {
    const user = userEvent.setup()
    const register = vi.spyOn(api.auth, 'register')
    render(<MemoryRouter><AuthProvider><AuthPage mode="seller" /></AuthProvider></MemoryRouter>)
    await user.type(screen.getByLabelText('Email'), 'seller@example.com')
    await user.type(screen.getByLabelText('Password'), 'password123')
    await user.click(screen.getByRole('button', { name: 'Register' }))
    expect(register).not.toHaveBeenCalled()
    expect(screen.getByLabelText('Store name')).toBeInvalid()
  })
  it('submits the store name to the seller registration endpoint', async () => {
    const user = userEvent.setup()
    const register = vi.spyOn(api.auth, 'register').mockResolvedValue({ token: 'test', user: { id: '1', email: 'seller@example.com', role: 'ROLE_SELLER', storeName: 'Shop' } })
    render(<MemoryRouter initialEntries={['/register/seller']}><AuthProvider><Routes>
      <Route path="/register/seller" element={<AuthPage mode="seller" />} /><Route path="/" element={<p>Registered</p>} />
    </Routes></AuthProvider></MemoryRouter>)
    await user.type(screen.getByLabelText('Email'), 'seller@example.com')
    await user.type(screen.getByLabelText('Password'), 'password123')
    await user.type(screen.getByLabelText('Store name'), 'Shop')
    await user.click(screen.getByRole('button', { name: 'Register' }))
    await waitFor(() => expect(register).toHaveBeenCalledWith('seller@example.com', 'password123', 'Shop'))
    expect(await screen.findByText('Registered')).toBeInTheDocument()
  })
})
describe('pagination', () => {
  it('requests the next server page and disables previous on the first page', async () => {
    const user = userEvent.setup()
    const onPage = vi.fn()
    render(<Table page={{ content: [{ name: 'First' }], page: 0, size: 1, totalElements: 2, totalPages: 2 }} columns={[{ title: 'Name', render: row => row.name }]} onPage={onPage} />)
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled()
    await user.click(screen.getByRole('button', { name: 'Next' }))
    expect(onPage).toHaveBeenCalledWith(1)
  })
  it('does not display money outside safe cent precision', () => {
    expect(money(2 ** 45)).toBe('Amount exceeds display precision')
  })
})
describe('cart', () => {
  it('updates quantity and checks out to the order page', async () => {
    const user = userEvent.setup()
    vi.spyOn(api.cart, 'list').mockResolvedValue([{ productId: 'p1', quantity: 1 }])
    vi.spyOn(api.products, 'detail').mockResolvedValue({ id: 'p1', sellerId: 's1', name: 'Book', description: null, price: 12, status: 'ACTIVE', createdAt: '', updatedAt: '' })
    const update = vi.spyOn(api.cart, 'update').mockResolvedValue()
    vi.spyOn(api.cart, 'checkout').mockResolvedValue({ id: 'o1', customerId: 'c1', status: 'PENDING', totalAmount: 12, paid: false, paymentId: null, refundedAmount: 0, createdAt: '', items: [] })
    render(<MemoryRouter initialEntries={['/cart']}><Routes><Route path="/cart" element={<CartPage />} /><Route path="/orders/:id" element={<p>Order created</p>} /></Routes></MemoryRouter>)
    const quantity = await screen.findByLabelText('Quantity')
    await user.clear(quantity); await user.type(quantity, '2')
    await user.click(screen.getByRole('button', { name: 'Update' }))
    await waitFor(() => expect(update).toHaveBeenCalledWith('p1', 2))
    await user.click(await screen.findByRole('button', { name: 'Checkout' }))
    expect(await screen.findByText('Order created')).toBeInTheDocument()
  })
})
describe('simulated payment', () => {
  it('reuses the idempotency key after a network failure', async () => {
    const user = userEvent.setup()
    vi.spyOn(api.orders, 'detail').mockResolvedValue({ id: 'o1', customerId: 'c1', status: 'PENDING', totalAmount: 12, paid: false, paymentId: null, refundedAmount: 0, createdAt: '', items: [] })
    const pay = vi.spyOn(api.orders, 'pay').mockRejectedValueOnce(new Error('Network failed')).mockResolvedValueOnce({ paymentId: 'pay1', orderId: 'o1', amount: 12, status: 'SUCCESS', createdAt: '' })
    render(<MemoryRouter initialEntries={['/orders/o1']}><Routes><Route path="/orders/:id" element={<OrderPage />} /></Routes></MemoryRouter>)
    await user.click(await screen.findByRole('button', { name: 'Simulate payment' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Network failed')
    await user.click(screen.getByRole('button', { name: 'Simulate payment' }))
    await waitFor(() => expect(pay).toHaveBeenCalledTimes(2))
    expect(pay.mock.calls[0][1]).toBe(pay.mock.calls[1][1])
    expect(await screen.findByText(/Simulated payment: SUCCESS/)).toBeInTheDocument()
  })
})
it('updates seller stock through the inventory API', async () => {
  const user = userEvent.setup()
  vi.spyOn(api.seller, 'stock').mockResolvedValue({ content: [{ productId: 'p1', sellerId: 's1', availableQuantity: 3, version: 1 }], page: 0, size: 20, totalElements: 1, totalPages: 1 })
  vi.spyOn(api.seller, 'lowStock').mockResolvedValue({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 })
  const update = vi.spyOn(api.seller, 'setStock').mockResolvedValue({ productId: 'p1', sellerId: 's1', availableQuantity: 5, version: 2 })
  render(<SellerInventory />)
  const quantity = await screen.findByLabelText('p1 available')
  await user.clear(quantity); await user.type(quantity, '5')
  await user.click(screen.getByRole('button', { name: 'Update stock' }))
  await waitFor(() => expect(update).toHaveBeenCalledWith('p1', 5))
})
it('allows an admin to advance a confirmed order to shipped', async () => {
  const user = userEvent.setup()
  const order = { id: 'o1', customerId: 'c1', status: 'CONFIRMED', totalAmount: 12, paid: true, paymentId: 'pay1', refundedAmount: 0, createdAt: '', items: [] }
  vi.spyOn(api.admin, 'orders').mockResolvedValue({ content: [order], page: 0, size: 20, totalElements: 1, totalPages: 1 })
  const update = vi.spyOn(api.admin, 'orderStatus').mockResolvedValue({ ...order, status: 'SHIPPED' })
  vi.spyOn(window, 'confirm').mockReturnValue(true)
  render(<AdminOrders />)
  await user.click(await screen.findByRole('button', { name: 'Mark shipped' }))
  await waitFor(() => expect(update).toHaveBeenCalledWith('o1', 'SHIPPED'))
})
