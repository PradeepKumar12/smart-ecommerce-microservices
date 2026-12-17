# PHASE-11: FRONTEND (CUSTOMER, SELLER, ADMIN)

Create `frontend/` with React + TypeScript + Vite. Structure: src/customer, src/seller, src/admin, src/shared.

Customer: register (with a separate seller registration page that asks for store name), login, products (search, filter, sort, pagination), details, cart, checkout with simulated payment, order history and tracking, profile.
Seller: dashboard, own products CRUD, inventory and low stock, orders, sales and revenue reports.
Admin: dashboard, customers, sellers, products, inventory, orders, payments, notifications, platform reports, mark orders SHIPPED and DELIVERED, enable/disable/suspend users.

Create:

- Axios client (VITE_API_BASE_URL points to the gateway, token interceptor, 401 handling)
- API service layer with typed responses per area
- AuthContext and protected routes per role
- Reusable components (table with server-side pagination, forms, loader, error message)

Rules: strict TypeScript, loading, empty and error states, money formatted with Intl.NumberFormat, no secrets in VITE_ variables.

Tests: Vitest + React Testing Library (protected routes, forms, tables, cart).
Verify: npm run build, npm run lint, npm test.

Use only free tools. Update README.md and docs/.

Stop after Frontend.
