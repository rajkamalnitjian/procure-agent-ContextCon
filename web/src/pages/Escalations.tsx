import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import type { EscalationTicket } from '../api/types'
import { StatusBadge } from '../components/StatusBadge'

export function Escalations() {
  const [tickets, setTickets] = useState<EscalationTicket[]>([])
  const load = useCallback(() => api.escalations().then(setTickets), [])
  useEffect(() => {
    load()
  }, [load])

  return (
    <section>
      <h1>Escalations</h1>
      <p className="muted">Requests the agent could not complete within policy, with a brief for a person.</p>
      {tickets.length === 0 && <p className="muted">Nothing needs a human right now.</p>}
      {tickets.map((t) => (
        <article key={t.id} className="card">
          <div className="row space">
            <strong>
              <Link to={`/requests/${t.requestId}`}>Request #{t.requestId}</Link> · {t.reasonCode}
            </strong>
            <StatusBadge status={t.status} />
          </div>
          <pre className="brief">{t.brief}</pre>
          <p><strong>Suggested next step:</strong> {t.suggestedAction}</p>
          {t.status === 'OPEN' && (
            <button onClick={() => api.resolveEscalation(t.id, 'Handled by finance').then(load)}>
              Mark resolved
            </button>
          )}
        </article>
      ))}
    </section>
  )
}
