import { label } from '../api/format'

const tone: Record<string, string> = {
  DELIVERED: 'good', ORDER_PLACED: 'good', PAID: 'good', APPROVED: 'good', PASS: 'good', RESOLVED: 'good', AGREED: 'good',
  AWAITING_APPROVAL: 'warn', APPROVAL_PENDING: 'warn', CLARIFYING: 'warn', NEEDS_APPROVAL: 'warn', PENDING: 'warn',
  AWAITING_SUPPLIER: 'warn',
  SUBMITTED: 'info', SOURCING: 'info', NEGOTIATING: 'info', POLICY_CHECK: 'info', PAYING: 'info', SHIPPED: 'info',
  IN_TRANSIT: 'info', DRAFT: 'neutral',
  ESCALATED: 'bad', CANCELLED: 'bad', BLOCK: 'bad', BLOCKED: 'bad', REJECTED: 'bad', DECLINED: 'bad', OPEN: 'bad',
}

/** Statuses where the agent is actively working: the badge pulses. */
const LIVE = new Set(['SUBMITTED', 'SOURCING', 'NEGOTIATING', 'POLICY_CHECK', 'PAYING'])

export function StatusBadge({ status }: { status: string }) {
  return <span className={`badge ${tone[status] ?? 'neutral'}${LIVE.has(status) ? ' live' : ''}`}>{label(status)}</span>
}
