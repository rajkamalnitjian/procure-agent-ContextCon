import { time } from '../api/format'
import type { DecisionEvent } from '../api/types'

/** The decision log: every step the agent, the policy engine and people took, with the reason. */
export function Timeline({ events }: { events: DecisionEvent[] }) {
  if (events.length === 0) return <p className="muted">No decisions yet.</p>
  return (
    <ol className="timeline">
      {events.map((e) => (
        <li key={e.id} className={`actor-${e.actor.toLowerCase()} type-${e.type.toLowerCase()}`}>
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
