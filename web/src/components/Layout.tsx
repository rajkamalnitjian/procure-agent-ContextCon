import { Navigate, NavLink, Outlet, useLocation } from 'react-router-dom'
import { PAGES, canOpen, homeFor } from '../auth/access'
import { useUser } from './UserContext'


export function Layout() {
  const { users, user, setUserId } = useUser()
  const location = useLocation()
  const links = PAGES.filter((p) => user && p.roles.includes(user.role))
  // Wait for the user list, then keep people on pages their role may open.
  const blocked = user && !canOpen(user.role, location.pathname)
  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">ProcureAgent</div>
        <nav>
          {links.map((l) => (
            <NavLink key={l.to} to={l.to} className={({ isActive }) => (isActive ? 'active' : '')}>
              {l.label}
            </NavLink>
          ))}
        </nav>
        <label className="switcher">
          Signed in as
          <select value={user?.id ?? ''} onChange={(e) => setUserId(Number(e.target.value))}>
            {users.map((u) => (
              <option key={u.id} value={u.id}>
                {u.name} ({u.role.toLowerCase()}{u.role === 'SUPPLIER' ? '' : `, ${u.costCenter}`})
              </option>
            ))}
          </select>
        </label>
      </header>
      <main>
        {!user ? (
          <p className="muted">Loading users…</p>
        ) : blocked ? (
          <Navigate to={homeFor(user.role)} replace />
        ) : (
          <Outlet key={user.id} />
        )}
      </main>
    </div>
  )
}
