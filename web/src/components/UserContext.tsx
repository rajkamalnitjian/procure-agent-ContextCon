import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { api } from '../api/client'
import type { AppUser } from '../api/types'

interface UserState {
  users: AppUser[]
  user: AppUser | null
  setUserId: (id: number) => void
}

const Ctx = createContext<UserState>({ users: [], user: null, setUserId: () => {} })

/** Demo login: pick who you are from a list. The choice is kept in localStorage. */
export function UserProvider({ children }: { children: ReactNode }) {
  const [users, setUsers] = useState<AppUser[]>([])
  const [userId, setUserIdState] = useState<number>(() => Number(localStorage.getItem('userId') ?? 2))

  useEffect(() => {
    api.users().then(setUsers).catch(() => setUsers([]))
  }, [])

  const setUserId = (id: number) => {
    localStorage.setItem('userId', String(id))
    setUserIdState(id)
  }

  const user = users.find((u) => u.id === userId) ?? null
  return <Ctx.Provider value={{ users, user, setUserId }}>{children}</Ctx.Provider>
}

export const useUser = () => useContext(Ctx)
