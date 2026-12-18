import axios from 'axios'
import type { AdminUser, AuthResponse, CartItem, Dashboard, Notification, Order, Page, Payment, Product, ProductInput, Sales, SellerOrder, Stock, User } from './types'

const TOKEN = 'smart-ecommerce-token'
export const client = axios.create({ baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080', timeout: 10000 })
export const session = {
  getToken: () => sessionStorage.getItem(TOKEN),
  setToken: (token: string) => sessionStorage.setItem(TOKEN, token),
  clear: () => sessionStorage.removeItem(TOKEN),
}
client.interceptors.request.use(config => {
  const token = session.getToken()
  if (token && !['/api/auth/login', '/api/auth/register', '/api/auth/register/seller'].includes(config.url ?? '')) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})
client.interceptors.response.use(response => response, error => {
  if (axios.isAxiosError(error) && error.response?.status === 401 && error.config?.headers?.Authorization && session.getToken()) {
    session.clear()
    window.dispatchEvent(new Event('session-expired'))
  }
  return Promise.reject(error)
})
export function errorMessage(error: unknown): string {
  if (axios.isAxiosError<{ message?: string }>(error)) return error.response?.data?.message || error.message
  return error instanceof Error ? error.message : 'An unexpected error occurred.'
}
const get = async <T>(url: string, params?: object) => (await client.get<T>(url, { params })).data
const post = async <T>(url: string, data?: object, headers?: Record<string, string>) => (await client.post<T>(url, data, { headers })).data
const patch = async <T>(url: string, data?: object) => (await client.patch<T>(url, data)).data
const put = async <T>(url: string, data: object) => (await client.put<T>(url, data)).data
const remove = async (url: string) => { await client.delete(url) }
const id = encodeURIComponent
export const api = {
  auth: {
    login: (email: string, password: string) => post<AuthResponse>('/api/auth/login', { email, password }),
    register: (email: string, password: string, storeName?: string) => post<AuthResponse>(storeName === undefined ? '/api/auth/register' : '/api/auth/register/seller', { email, password, ...(storeName === undefined ? {} : { storeName }) }),
    me: () => get<User>('/api/auth/me'),
  },
  products: {
    search: (params: object) => get<Page<Product>>('/api/products', params),
    detail: (productId: string) => get<Product>(`/api/products/${id(productId)}`),
    own: (page: number) => get<Page<Product>>('/api/seller/products', { page }),
    create: (product: ProductInput) => post<Product>('/api/products', product),
    update: (productId: string, product: ProductInput) => put<Product>(`/api/products/${id(productId)}`, product),
    delete: (productId: string) => remove(`/api/products/${id(productId)}`),
    admin: (page: number) => get<Page<Product>>('/api/admin/products', { page }),
    disable: (productId: string) => patch<Product>(`/api/admin/products/${id(productId)}/disable`),
    adminDelete: (productId: string) => remove(`/api/admin/products/${id(productId)}`),
  },
  cart: {
    list: () => get<CartItem[]>('/api/cart'),
    add: (productId: string, quantity: number) => post<void>('/api/cart/items', { productId, quantity }),
    update: (productId: string, quantity: number) => put<void>(`/api/cart/items/${id(productId)}`, { quantity }),
    remove: (productId: string) => remove(`/api/cart/items/${id(productId)}`),
    checkout: () => post<Order>('/api/orders/checkout'),
  },
  orders: {
    list: (page: number) => get<Page<Order>>('/api/orders', { page }),
    detail: (orderId: string) => get<Order>(`/api/orders/${id(orderId)}`),
    cancel: (orderId: string) => post<Order>(`/api/orders/${id(orderId)}/cancel`),
    pay: (orderId: string, key: string) => post<Payment>(`/api/payments/orders/${id(orderId)}`, undefined, { 'Idempotency-Key': key }),
    payment: (orderId: string) => get<Payment>(`/api/payments/orders/${id(orderId)}`),
  },
  seller: {
    dashboard: () => get<Dashboard>('/api/seller/dashboard'),
    sales: () => get<Sales>('/api/seller/sales'),
    orders: (page: number) => get<Page<SellerOrder>>('/api/seller/orders', { page }),
    stock: (page: number) => get<Page<Stock>>('/api/seller/stock', { page }),
    lowStock: (page: number) => get<Page<Stock>>('/api/seller/stock/low', { page }),
    setStock: (productId: string, availableQuantity: number) => put<Stock>(`/api/seller/stock/${id(productId)}`, { availableQuantity }),
  },
  admin: {
    users: (page: number, role: string) => get<Page<AdminUser>>('/api/admin/users', { page, role }),
    userStatus: (userId: string, action: 'enable' | 'disable' | 'suspend') => patch<AdminUser>(`/api/admin/users/${id(userId)}/${action}`),
    orders: (page: number) => get<Page<Order>>('/api/admin/orders', { page }),
    orderStatus: (orderId: string, status: 'SHIPPED' | 'DELIVERED') => patch<Order>(`/api/admin/orders/${id(orderId)}/status`, { status }),
    inventory: (page: number) => get<Page<Stock>>('/api/admin/inventory', { page }),
    payments: (page: number) => get<Page<Payment>>('/api/admin/payments', { page }),
    notifications: (page: number) => get<Page<Notification>>('/api/admin/notifications', { page }),
    sales: () => get<Sales>('/api/admin/sales'),
  },
}
