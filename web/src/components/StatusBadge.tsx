import { label } from '../api/format'

const tone: Record<string, string> = {
  DELIVERED: 'good', ORDER_PLACED: 'good', PAID: 'good', APPROVED: 'good', PASS: 'good', RESOLVED: 'good', AGREED: 'good',
  AWAITING_APPROVAL: 'warn', APPROVAL_PENDING: 'warn',
  AWAITING_SUPPLIER: 'warn', NEGOTIATING: 'warn', CLARIFYING: 'warn', NEEDS_APPROVAL: 'warn', PENDING: 'warn',
  ESCALATED: 'bad', CANCELLED: 'bad', BLOCK: 'bad', REJECTED: 'bad', DECLINED: 'bad', OPEN: 'bad',
}

export function StatusBadge({ status }: { status: string }) {
  return <span className={`badge ${tone[status] ?? 'neutral'}`}>{label(status)}</span>
}
