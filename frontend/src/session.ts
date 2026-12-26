import { useQuery, useQueryClient } from '@tanstack/react-query'
import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { api, ApiError, tokenStore } from './api'
import type { Me } from './types'

interface Session {
  me: Me
  can: (permission: string) => boolean
  logout: () => void
  /** Goes on with the token of a new password. */
  renew: (token: string) => void
}

export const SessionContext = createContext<Session | null>(null)

export function useSession(): Session {
  const session = useContext(SessionContext)
  if (!session) throw new Error('useSession outside SessionContext')
  return session
}

/** Who is using the app. Without a session there is no `session` and the app shows the login. */
export function useCurrentSession() {
  const queryClient = useQueryClient()
  const [token, setToken] = useState(tokenStore.get())
  const [expired, setExpired] = useState(false)
  const query = useQuery({ queryKey: ['me'], queryFn: () => api.get<Me>('/auth/me'), enabled: !!token, retry: false })

  // Nothing that one person loaded stays in memory for the next one to sign in on this computer.
  const leave = useCallback((because: { expired: boolean }) => {
    tokenStore.clear()
    queryClient.clear()
    setToken(null)
    setExpired(because.expired)
  }, [queryClient])

  const enter = useCallback((newToken: string) => {
    tokenStore.set(newToken)
    setToken(newToken)
    setExpired(false)
    queryClient.invalidateQueries({ queryKey: ['me'] })
  }, [queryClient])

  useEffect(() => {
    const onExpired = () => leave({ expired: true })
    window.addEventListener('vitales:expired', onExpired)
    return () => window.removeEventListener('vitales:expired', onExpired)
  }, [leave])

  const me = token ? query.data : undefined
  const session = useMemo<Session | null>(() => me ? {
    me,
    can: (permission) => !me.mustChangePassword && me.permissions.includes(permission),
    logout: () => leave({ expired: false }),
    renew: enter,
  } : null, [me, leave, enter])
  return {
    session,
    loading: !!token && query.isLoading,
    /** The system did not answer: that is not the same as being signed out. */
    error: token && query.error instanceof ApiError && query.error.status !== 401 ? query.error : null,
    retry: () => query.refetch(),
    expired,
    enter,
  }
}
