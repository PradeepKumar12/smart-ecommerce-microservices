# PHASE-10: SELLER AND ADMIN APIS

Complete role-based APIs through the gateway.

Seller (ROLE_SELLER, always scoped to the logged-in seller):

- Dashboard summary: stock, sold quantity, total orders, earnings, low-stock alerts
- Own orders (own items only), daily and monthly sales, revenue report (gross, refunds, net)

Admin (ROLE_ADMIN, /api/admin/**):

- Customers and sellers: list, view, enable, disable, suspend (publish events so other services react)
- Products: list all, disable, delete
- Orders, inventory, payments and notifications monitoring (paginated, filterable)
- Orders: mark CONFIRMED as SHIPPED and SHIPPED as DELIVERED (admin only; other transitions 409)
- Platform sales reports

Rules:

- A disabled user cannot log in. Admin cannot disable themselves
- Admin data changes are logged without sensitive data
- Other sellers' resources return 404

Tests: authorization matrix (anonymous 401, customer 403, seller 403 on admin routes, admin 200), ownership tests, report accuracy tests.

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after Seller and Admin APIs.
