import { time } from '../api/format'
import type { DecisionEvent } from '../api/types'
import { Icon, type IconName } from './Icon'

const BY_TYPE: Record<string, IconName> = {
  REQUEST_SUBMITTED: 'send', SUPPLIERS_SCORED: 'store', NEGOTIATION_OFFER: 'rupee', NEGOTIATION_ROUND: 'rupee',
  NEGOTIATION_AGREED: 'check', SUPPLIER_REPLIED: 'store', APPROVAL_REQUESTED: 'clock', APPROVAL_DECIDED: 'check',
  CARD_ISSUED: 'card', PAYMENT_CAPTURED: 'card', PAYMENT_DECLINED: 'card', CARD_REFUSED: 'card', ORDER_PLACED: 'box',
  SHIPMENT_UPDATE: 'truck', ESCALATED: 'alert', AGENT_ERROR: 'alert', QUESTION_ASKED: 'sparkle',
}
const BY_ACTOR: Record<string, IconName> = { AGENT: 'bot', POLICY: 'shield', USER: 'user', SUPPLIER: 'store', SYSTEM: 'sparkle' }

/** The decision log: every step the agent, the policy engine and people took, with the reason. */
export function Timeline({ events }: { events: DecisionEvent[] }) {
  if (events.length === 0) return <p className="muted">No decisions yet.</p>
  return (
    <ol className="timeline">
      {events.map((e) => (
        <li key={e.id} className={`actor-${e.actor.toLowerCase()} type-${e.type.toLowerCase()}`}>
          <span className="tl-icon"><Icon name={BY_TYPE[e.type] ?? (e.type.startsWith('SHIPMENT') ? 'truck' : undefined) ?? BY_ACTOR[e.actor] ?? 'sparkle'} size={15} /></span>
          <div className="timeline-head">
            <span className="actor">{e.actor}</span>
            <span className="muted">{time(e.createdAt)}</span>
          </div>
          <div className="summary">{e.summary}</div>
          {e.reason && <div className="reason">{e.reason}</div>}
        </li>
      ))}
    </ol>
  )
}
