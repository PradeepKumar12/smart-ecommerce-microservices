export type Role = 'ROLE_CUSTOMER' | 'ROLE_SELLER' | 'ROLE_ADMIN'
export interface User { id: string; email: string; role: Role; storeName: string | null }
export interface AuthResponse { token: string; user: User }
export interface Page<T> { content: T[]; page: number; size: number; totalElements: number; totalPages: number }
export interface Product {
  id: string; sellerId: string; name: string; description: string | null
  price: number; status: string; createdAt: string; updatedAt: string
}
export interface ProductInput { name: string; description: string; price: string }
export interface Stock { productId: string; sellerId: string; availableQuantity: number; version: number }
export interface CartItem { productId: string; quantity: number }
export interface OrderItem { productId: string; productName: string; sellerId: string; unitPrice: number; quantity: number; lineTotal: number }
export interface Order {
  id: string; customerId: string; status: string; totalAmount: number; paid: boolean
  paymentId: string | null; refundedAmount: number; createdAt: string; items: OrderItem[]
}
export interface SellerOrder { id: string; status: string; createdAt: string; items: OrderItem[] }
export interface PeriodSales { period: string; soldQuantity: number; totalOrders: number; gross: number; refunds: number; netRevenue: number }
export interface Sales { soldQuantity: number; totalOrders: number; gross: number; refunds: number; netRevenue: number; daily: PeriodSales[]; monthly: PeriodSales[] }
export interface Dashboard { stock: Page<Stock>; lowStock: Page<Stock>; sales: Sales }
export interface AdminUser extends User { status: 'ACTIVE' | 'DISABLED' | 'SUSPENDED' }
export interface Payment { paymentId: string; orderId: string; amount: number; status: string; failureReason?: string | null; createdAt: string }
export interface Notification { id: string; type: string; recipient: string; subject: string; body: string; relatedId: string; createdAt: string }
