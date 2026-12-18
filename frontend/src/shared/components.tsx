import { useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import type { Page, Sales } from './types'
import { errorMessage } from './api'

export const isSafeMoney = (value: number) => Number.isFinite(value) && Math.abs(value) < 2 ** 45
export const money = (value: number) => isSafeMoney(value)
  ? new Intl.NumberFormat(undefined, { style: 'currency', currency: 'USD' }).format(value)
  : 'Amount exceeds display precision'

export function useResource<T>(load: () => Promise<T>) {
  const [data, setData] = useState<T | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const [version, setVersion] = useState(0)
  useEffect(() => {
    let active = true
    setLoading(true)
    setError(null)
    load().then(value => { if (active) setData(value) })
      .catch(reason => { if (active) setError(errorMessage(reason)) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [load, version])
  return { data, error, loading, reload: () => setVersion(value => value + 1) }
}
export function State({ loading, error, children }: { loading: boolean; error: string | null; children: ReactNode }) {
  if (loading) return <p role="status">Loading...</p>
  if (error) return <p role="alert">{error}</p>
  return children
}
export function Table<T>({ page, columns, onPage }: {
  page: Page<T>; columns: { title: string; render: (row: T) => ReactNode }[]; onPage: (page: number) => void
}) {
  return <>
    {page.content.length === 0 ? <p>No results found.</p> : <div className="table-scroll"><table>
      <thead><tr>{columns.map(column => <th key={column.title}>{column.title}</th>)}</tr></thead>
      <tbody>{page.content.map((row, index) => <tr key={index}>{columns.map(column => <td key={column.title}>{column.render(row)}</td>)}</tr>)}</tbody>
    </table></div>}
    <nav aria-label="Pagination">
      <button disabled={page.page <= 0} onClick={() => onPage(page.page - 1)}>Previous</button>
      <span> Page {page.totalPages ? page.page + 1 : 0} of {page.totalPages} ({page.totalElements} total) </span>
      <button disabled={page.page + 1 >= page.totalPages} onClick={() => onPage(page.page + 1)}>Next</button>
    </nav>
  </>
}
export function SalesReport({ sales }: { sales: Sales }) {
  return <>
    <p>Orders: {sales.totalOrders} | Units: {sales.soldQuantity} | Gross: {money(sales.gross)} | Refunds: {money(sales.refunds)} | Net: {money(sales.netRevenue)}</p>
    {(['daily', 'monthly'] as const).map(period => <section key={period}><h3>{period === 'daily' ? 'Daily' : 'Monthly'} sales (UTC)</h3>
      {sales[period].length === 0 ? <p>No sales yet.</p> : <ul>{sales[period].map(row => <li key={row.period}>{row.period}: {row.totalOrders} orders, {money(row.netRevenue)} net</li>)}</ul>}
    </section>)}
  </>
}
