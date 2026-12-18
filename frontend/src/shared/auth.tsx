import { createContext, useCallback, useContext, useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router-dom'
import { api, errorMessage, session } from './api'
import type { AuthResponse, Role, User } from './types'

interface AuthState {
  user: User | null
  loading: boolean
  error: string | null
  signIn: (response: AuthResponse) => void
  signOut: () => void
  retry: () => void
}
const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const navigate = useNavigate()
  const location = useLocation()
  const [user, setUser] = useState<User | null>(null)
  const [loading, setLoading] = useState(Boolean(session.getToken()))
  const [error, setError] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)
  const signOut = useCallback(() => { session.clear(); setUser(null); setError(null); setLoading(false) }, [])
  const signIn = useCallback((response: AuthResponse) => {
    session.setToken(response.token)
    setUser(response.user)
    setError(null)
    setLoading(false)
  }, [])
  useEffect(() => {
    const expired = () => {
      signOut()
      navigate('/login', { replace: true, state: { from: location.pathname } })
    }
    window.addEventListener('session-expired', expired)
    return () => window.removeEventListener('session-expired', expired)
  }, [signOut, navigate, location.pathname])
  useEffect(() => {
    const token = session.getToken()
    if (!token) return
    let active = true
    api.auth.me().then(value => { if (active && session.getToken() === token) setUser(value) })
      .catch(reason => { if (active && session.getToken() === token) setError(errorMessage(reason)) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [attempt])
  const retry = () => { setError(null); setLoading(true); setAttempt(value => value + 1) }
  return <AuthContext.Provider value={{ user, loading, error, signIn, signOut, retry }}>{children}</AuthContext.Provider>
}
export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) throw new Error('AuthProvider is missing')
  return context
}
export function ProtectedRoute({ roles, children }: { roles: Role[]; children: ReactNode }) {
  const { user, loading, error, retry } = useAuth()
  const location = useLocation()
  if (loading) return <p role="status">Loading session...</p>
  if (error) return <div role="alert">Unable to verify your session: {error} <button onClick={retry}>Retry</button></div>
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname }} />
  if (!roles.includes(user.role)) return <div role="alert">You do not have access to this page.</div>
  return children
}
