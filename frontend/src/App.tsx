import { lazy, Suspense } from 'react'
import { BrowserRouter, Link, Route, Routes } from 'react-router-dom'
import { AuthProvider, ProtectedRoute, useAuth } from './shared/auth'
import type { Role } from './shared/types'
import type { ReactNode } from 'react'

const AdminDashboard = lazy(() => import('./admin/AdminPages').then(page => ({ default: page.AdminDashboard })))
const AdminInventory = lazy(() => import('./admin/AdminPages').then(page => ({ default: page.AdminInventory })))
const AdminNotifications = lazy(() => import('./admin/AdminPages').then(page => ({ default: page.AdminNotifications })))
const AdminOrders = lazy(() => import('./admin/AdminPages').then(page => ({ default: page.AdminOrders })))
const AdminPayments = lazy(() => import('./admin/AdminPages').then(page => ({ default: page.AdminPayments })))
const AdminProducts = lazy(() => import('./admin/AdminPages').then(page => ({ default: page.AdminProducts })))
const AdminUsers = lazy(() => import('./admin/AdminPages').then(page => ({ default: page.AdminUsers })))
const CartPage = lazy(() => import('./customer/CustomerPages').then(page => ({ default: page.CartPage })))
const OrderPage = lazy(() => import('./customer/CustomerPages').then(page => ({ default: page.OrderPage })))
const OrdersPage = lazy(() => import('./customer/CustomerPages').then(page => ({ default: page.OrdersPage })))
const ProductPage = lazy(() => import('./customer/CustomerPages').then(page => ({ default: page.ProductPage })))
const ProductsPage = lazy(() => import('./customer/CustomerPages').then(page => ({ default: page.ProductsPage })))
const ProfilePage = lazy(() => import('./customer/CustomerPages').then(page => ({ default: page.ProfilePage })))
const SellerDashboard = lazy(() => import('./seller/SellerPages').then(page => ({ default: page.SellerDashboard })))
const SellerInventory = lazy(() => import('./seller/SellerPages').then(page => ({ default: page.SellerInventory })))
const SellerOrders = lazy(() => import('./seller/SellerPages').then(page => ({ default: page.SellerOrders })))
const SellerProducts = lazy(() => import('./seller/SellerPages').then(page => ({ default: page.SellerProducts })))
const SellerSales = lazy(() => import('./seller/SellerPages').then(page => ({ default: page.SellerSales })))
const AuthPage = lazy(() => import('./shared/AuthPages').then(page => ({ default: page.AuthPage })))

function Guard({ role, children }: { role: Role; children: ReactNode }) {
  return <ProtectedRoute roles={[role]}>{children}</ProtectedRoute>
}
function Layout() {
  const { user, signOut } = useAuth()
  return <>
    <header><Link className="brand" to="/">Smart Ecommerce</Link>
      <nav aria-label="Main navigation">
        <Link to="/">Products</Link>
        {!user && <><Link to="/login">Sign in</Link><Link to="/register">Register</Link><Link to="/register/seller">Sell with us</Link></>}
        {user?.role === 'ROLE_CUSTOMER' && <><Link to="/cart">Cart</Link><Link to="/orders">Orders</Link></>}
        {user?.role === 'ROLE_SELLER' && <><Link to="/seller">Dashboard</Link><Link to="/seller/products">My products</Link><Link to="/seller/inventory">Inventory</Link><Link to="/seller/orders">Orders</Link><Link to="/seller/sales">Sales</Link></>}
        {user?.role === 'ROLE_ADMIN' && <><Link to="/admin">Dashboard</Link><Link to="/admin/customers">Customers</Link><Link to="/admin/sellers">Sellers</Link><Link to="/admin/products">Products</Link><Link to="/admin/inventory">Inventory</Link><Link to="/admin/orders">Orders</Link><Link to="/admin/payments">Payments</Link><Link to="/admin/notifications">Notifications</Link></>}
        {user && <><Link to="/profile">Profile</Link><button onClick={signOut}>Sign out</button></>}
      </nav>
    </header>
    <main><Suspense fallback={<p role="status">Loading page...</p>}><Routes>
      <Route path="/" element={<ProductsPage />} />
      <Route path="/products/:id" element={<ProductPage />} />
      <Route path="/login" element={<AuthPage mode="login" />} />
      <Route path="/register" element={<AuthPage mode="customer" />} />
      <Route path="/register/seller" element={<AuthPage mode="seller" />} />
      <Route path="/profile" element={<ProtectedRoute roles={['ROLE_CUSTOMER', 'ROLE_SELLER', 'ROLE_ADMIN']}><ProfilePage /></ProtectedRoute>} />
      <Route path="/cart" element={<Guard role="ROLE_CUSTOMER"><CartPage /></Guard>} />
      <Route path="/orders" element={<Guard role="ROLE_CUSTOMER"><OrdersPage /></Guard>} />
      <Route path="/orders/:id" element={<Guard role="ROLE_CUSTOMER"><OrderPage /></Guard>} />
      <Route path="/seller" element={<Guard role="ROLE_SELLER"><SellerDashboard /></Guard>} />
      <Route path="/seller/products" element={<Guard role="ROLE_SELLER"><SellerProducts /></Guard>} />
      <Route path="/seller/inventory" element={<Guard role="ROLE_SELLER"><SellerInventory /></Guard>} />
      <Route path="/seller/orders" element={<Guard role="ROLE_SELLER"><SellerOrders /></Guard>} />
      <Route path="/seller/sales" element={<Guard role="ROLE_SELLER"><SellerSales /></Guard>} />
      <Route path="/admin" element={<Guard role="ROLE_ADMIN"><AdminDashboard /></Guard>} />
      <Route path="/admin/customers" element={<Guard role="ROLE_ADMIN"><AdminUsers role="ROLE_CUSTOMER" /></Guard>} />
      <Route path="/admin/sellers" element={<Guard role="ROLE_ADMIN"><AdminUsers role="ROLE_SELLER" /></Guard>} />
      <Route path="/admin/products" element={<Guard role="ROLE_ADMIN"><AdminProducts /></Guard>} />
      <Route path="/admin/inventory" element={<Guard role="ROLE_ADMIN"><AdminInventory /></Guard>} />
      <Route path="/admin/orders" element={<Guard role="ROLE_ADMIN"><AdminOrders /></Guard>} />
      <Route path="/admin/payments" element={<Guard role="ROLE_ADMIN"><AdminPayments /></Guard>} />
      <Route path="/admin/notifications" element={<Guard role="ROLE_ADMIN"><AdminNotifications /></Guard>} />
      <Route path="*" element={<section><h1>Page not found</h1><Link to="/">Return to products</Link></section>} />
    </Routes></Suspense><p className="currency-note">Prices displayed in USD; the API does not specify a currency.</p></main>
  </>
}
export default function App() {
  return <BrowserRouter><AuthProvider><Layout /></AuthProvider></BrowserRouter>
}
