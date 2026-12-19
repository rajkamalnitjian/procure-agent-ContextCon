import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import { api, session, setUnauthorizedHandler, type Session } from '../api/client'
import type { AppUser } from '../api/types'

interface AuthState {
  user: AppUser | null
  /** True until a saved session has been checked with the server. */
  loading: boolean
  signIn: (s: Session) => void
  signOut: () => void
}

const Ctx = createContext<AuthState>({ user: null, loading: true, signIn: () => {}, signOut: () => {} })

/** Who is signed in. The session token lives in localStorage and is checked with GET /auth/me on load. */
export function UserProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AppUser | null>(null)
  const [loading, setLoading] = useState(() => !!session.get())

  const signOut = useCallback(() => {
    session.clear()
    setUser(null)
  }, [])

  useEffect(() => {
    setUnauthorizedHandler(signOut)
    if (!session.get()) return
    api.me()
      .then(setUser)
      .catch(() => session.clear())
      .finally(() => setLoading(false))
  }, [signOut])

  const signIn = (s: Session) => {
    session.set(s.token)
    setUser(s.user)
    setLoading(false)
  }

  return <Ctx.Provider value={{ user, loading, signIn, signOut }}>{children}</Ctx.Provider>
}

export const useUser = () => useContext(Ctx)
