import { useQuery, useQueryClient } from '@tanstack/react-query'
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api, tokenStore } from './api'
import type { Me } from './types'

interface Session {
  me: Me
  can: (permission: string) => boolean
  logout: () => void
}

const SessionContext = createContext<Session | null>(null)

export function useSession(): Session {
  const session = useContext(SessionContext)
  if (!session) throw new Error('useSession outside SessionProvider')
  return session
}

export function SessionProvider({ me, children }: { me: Me; children: ReactNode }) {
  const queryClient = useQueryClient()
  const logout = useCallback(() => {
    tokenStore.clear()
    queryClient.clear()
    window.dispatchEvent(new Event('vitales:logout'))
  }, [queryClient])
  const value = useMemo<Session>(() => ({
    me, logout, can: (permission) => me.permissions.includes(permission),
  }), [me, logout])
  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>
}

/** Loads the current user when there is a token; `null` means "show the login". */
export function useCurrentUser() {
  const [token, setToken] = useState(tokenStore.get())
  useEffect(() => {
    const onLogout = () => setToken(null)
    window.addEventListener('vitales:logout', onLogout)
    return () => window.removeEventListener('vitales:logout', onLogout)
  }, [])
  const me = useQuery({ queryKey: ['me', token], queryFn: () => api.get<Me>('/auth/me'), enabled: !!token, retry: false })
  return {
    me: token ? me.data ?? null : null,
    loading: !!token && me.isLoading,
    onLogin: () => setToken(tokenStore.get()),
  }
}
