import { Navigate, NavLink, Outlet, useLocation } from 'react-router-dom'
import { PAGES, canOpen, homeFor } from '../auth/access'
import { Icon } from './Icon'
import { Avatar } from './Ui'
import { useUser } from './UserContext'

export function Layout() {
  const { user, loading, signOut } = useUser()
  const location = useLocation()
  const links = PAGES.filter((p) => user && p.roles.includes(user.role))
  if (loading) return <div className="auth-loading"><span className="spinner" /> Checking your session…</div>
  if (!user) {
    const next = location.pathname + location.search
    return <Navigate to={next === '/' ? '/signin' : `/signin?next=${encodeURIComponent(next)}`} replace />
  }
  // Keep people on pages their role may open.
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
          <div className="email" title={user.email}>{user.email}</div>
          <button className="ghost signout" onClick={signOut}>
            <Icon name="logout" size={15} /> Sign out
          </button>
        </div>
      </aside>
      <main>
        {blocked ? (
          <Navigate to={homeFor(user.role)} replace />
        ) : (
          <Outlet key={user.id} />
        )}
      </main>
    </div>
  )
}
