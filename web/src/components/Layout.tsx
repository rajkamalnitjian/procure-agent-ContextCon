import { NavLink, Outlet } from 'react-router-dom'
import { useUser } from './UserContext'

const links = [
  { to: '/new', label: 'New request' },
  { to: '/requests', label: 'Requests' },
  { to: '/approvals', label: 'Approvals' },
  { to: '/supplier', label: 'Supplier inbox' },
  { to: '/orders', label: 'Orders' },
  { to: '/escalations', label: 'Escalations' },
  { to: '/policy', label: 'Policy' },
]

export function Layout() {
  const { users, user, setUserId } = useUser()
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
                {u.name} ({u.role.toLowerCase()}, {u.costCenter})
              </option>
            ))}
          </select>
        </label>
      </header>
      <main>
        <Outlet />
      </main>
    </div>
  )
}
