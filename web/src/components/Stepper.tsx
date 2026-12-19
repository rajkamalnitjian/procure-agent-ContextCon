import type { DecisionEvent } from '../api/types'
import { Icon } from './Icon'

const STEPS = ['Submitted', 'Sourcing', 'Negotiating', 'Policy check', 'Approval', 'Paid', 'Delivered']

/** How far a request got, worked out from its decision log and status. */
function reached(status: string, events: DecisionEvent[]): number {
  const has = (pred: (e: DecisionEvent) => boolean) => events.some(pred)
  let i = 0
  if (has((e) => e.type === 'SUPPLIERS_SCORED')) i = 1
  if (has((e) => e.type.startsWith('NEGOTIATION_AGREED')) || has((e) => e.type === 'SUPPLIER_REPLIED' && /accepted/.test(e.summary))
    || has((e) => e.type === 'NEGOTIATION_ROUND' && /agreed|accept/.test(e.summary))) i = 2
  if (has((e) => e.type === 'POLICY_PASS' || e.type === 'POLICY_NEEDS_APPROVAL')) i = 3
  if (has((e) => e.type === 'APPROVED') || has((e) => e.type === 'POLICY_PASS')) i = Math.max(i, 4)
  if (has((e) => e.type === 'PAYMENT_CAPTURED')) i = 5
  if (status === 'DELIVERED') i = 6
  return i
}

export function Stepper({ status, events }: { status: string; events: DecisionEvent[] }) {
  const done = reached(status, events)
  const stopped = status === 'ESCALATED' || status === 'CANCELLED'
  return (
    <div className="stepper" aria-label="Progress">
      {STEPS.map((label, i) => {
        const state = i <= done ? 'done' : i === done + 1 ? (stopped ? 'failed' : 'current') : ''
        return (
          <div key={label} style={{ display: 'contents' }}>
            {i > 0 && <div className={`step-line ${i <= done ? 'done' : ''}`} />}
            <div className={`step ${state}`}>
              <span className="dot">
                {state === 'done' ? <Icon name="check" size={13} /> : state === 'failed' ? <Icon name="x" size={13} /> : i + 1}
              </span>
              {label}
            </div>
          </div>
        )
      })}
    </div>
  )
}
