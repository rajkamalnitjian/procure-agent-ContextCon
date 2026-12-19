import { Navigate, NavLink, Outlet, useLocation } from 'react-router-dom'
import { PAGES, canOpen, homeFor } from '../auth/access'
import { Icon } from './Icon'
import { Avatar } from './Ui'
import { useUser } from './UserContext'

export function Layout() {
  const { users, user, setUserId } = useUser()
  const location = useLocation()
  const links = PAGES.filter((p) => user && p.roles.includes(user.role))
  // Wait for the user list, then keep people on pages their role may open.
  const blocked = user && !canOpen(user.role, location.pathname)
  return (
    <div className="app">
      <aside className="sidebar">
        <div className="brand">
          <span className="brand-mark"><Icon name="sparkle" size={16} /></span>
          ProcureAgent
        </div>
        <nav>
          {links.map((l) => (
            <NavLink key={l.to} to={l.to} className={({ isActive }) => (isActive ? 'active' : '')}>
              <Icon name={l.icon} />
              {l.label}
            </NavLink>
          ))}
        </nav>
        <div className="usercard">
          {user && (
            <div className="who">
              <Avatar name={user.name} id={user.id} />
              <div>
                <div className="name">{user.name.replace(/\s*\(.*\)/, '')}</div>
                <div className="role">
                  {user.role.toLowerCase()}{user.role === 'SUPPLIER' ? '' : ` · ${user.costCenter}`}
                </div>
              </div>
            </div>
          )}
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
        </div>
      </aside>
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
