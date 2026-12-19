import type { Role } from '../api/types'
import type { IconName } from '../components/Icon'

/** Pages in the top bar, and who sees them. The backend enforces the same rules on every API call. */
export const PAGES: { to: string; label: string; icon: IconName; roles: Role[] }[] = [
  { to: '/new', label: 'New request', icon: 'plus', roles: ['REQUESTER', 'MANAGER'] },
  { to: '/requests', label: 'Requests', icon: 'list', roles: ['REQUESTER', 'MANAGER', 'FINANCE'] },
  { to: '/approvals', label: 'Approvals', icon: 'checkCircle', roles: ['MANAGER', 'FINANCE'] },
  { to: '/supplier', label: 'Supplier inbox', icon: 'inbox', roles: ['SUPPLIER'] },
  { to: '/orders', label: 'Orders', icon: 'box', roles: ['REQUESTER', 'MANAGER', 'FINANCE'] },
  { to: '/escalations', label: 'Escalations', icon: 'alert', roles: ['MANAGER', 'FINANCE'] },
  { to: '/policy', label: 'Policy', icon: 'shield', roles: ['MANAGER', 'FINANCE'] },
]

export function canOpen(role: Role | undefined, path: string): boolean {
  if (!role) return false
  if (/^\/requests\/\d+$/.test(path)) return role !== 'SUPPLIER'
  const page = PAGES.find((p) => p.to === path)
  return page ? page.roles.includes(role) : false
}

/** Where a user lands after signing in. */
export function homeFor(role: Role | undefined): string {
  return PAGES.find((p) => role && p.roles.includes(role))?.to ?? '/requests'
}
