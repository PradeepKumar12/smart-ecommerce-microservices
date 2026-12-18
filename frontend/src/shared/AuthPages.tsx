import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { api, errorMessage } from './api'
import { useAuth } from './auth'

export function AuthPage({ mode }: { mode: 'login' | 'customer' | 'seller' }) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [storeName, setStoreName] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const { user, signIn } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  if (user) return <Navigate to="/" replace />
  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true); setError(null)
    try {
      const response = mode === 'login' ? await api.auth.login(email, password)
        : await api.auth.register(email, password, mode === 'seller' ? storeName.trim() : undefined)
      signIn(response)
      const from = (location.state as { from?: string } | null)?.from
      navigate(from?.startsWith('/') && !from.startsWith('//') ? from : '/', { replace: true })
    } catch (reason) { setError(errorMessage(reason)) } finally { setBusy(false) }
  }
  return <section><h1>{mode === 'login' ? 'Sign in' : mode === 'seller' ? 'Seller registration' : 'Customer registration'}</h1>
    <form onSubmit={submit}>
      <label>Email <input type="email" required maxLength={255} value={email} onChange={event => setEmail(event.target.value)} /></label>
      <label>Password <input type="password" required minLength={mode === 'login' ? undefined : 8} maxLength={72} value={password} onChange={event => setPassword(event.target.value)} /></label>
      {mode === 'seller' && <label>Store name <input required maxLength={150} value={storeName} onChange={event => setStoreName(event.target.value)} /></label>}
      {error && <p role="alert">{error}</p>}
      <button disabled={busy}>{busy ? 'Please wait...' : mode === 'login' ? 'Sign in' : 'Register'}</button>
    </form>
    <p><Link to="/login">Sign in</Link> | <Link to="/register">Customer registration</Link> | <Link to="/register/seller">Seller registration</Link></p>
  </section>
}
