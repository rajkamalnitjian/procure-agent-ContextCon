import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { label, when } from '../api/format'
import type { EscalationTicket } from '../api/types'
import { Icon } from '../components/Icon'
import { StatusBadge } from '../components/StatusBadge'
import { useToast } from '../components/Toast'
import { Empty, PageHead, Stat } from '../components/Ui'
import { useUser } from '../components/UserContext'

export function Escalations() {
  const { user } = useUser()
  const toast = useToast()
  const [tickets, setTickets] = useState<EscalationTicket[]>([])
  const [filter, setFilter] = useState<'OPEN' | 'ALL'>('ALL')
  const load = useCallback(() => api.escalations().then(setTickets), [])
  useEffect(() => {
    load()
  }, [load])

  const resolve = async (t: EscalationTicket) => {
    await api.resolveEscalation(t.id, 'Handled by finance')
    toast(`Escalation for request #${t.requestId} resolved`)
    load()
  }

  const open = tickets.filter((t) => t.status === 'OPEN')
  const shown = filter === 'OPEN' ? open : tickets

  return (
    <section>
      <PageHead title="Escalations" subtitle="Requests the agent could not complete within policy, with a brief for a person." />
      <div className="stats">
        <Stat icon="alert" label="Open" value={open.length} tone="bad" />
        <Stat icon="checkCircle" label="Resolved" value={tickets.length - open.length} tone="good" />
      </div>
      <div className="chips" style={{ marginBottom: '1rem' }}>
        <button className={`chip ${filter === 'ALL' ? 'on' : ''}`} onClick={() => setFilter('ALL')}>All</button>
        <button className={`chip ${filter === 'OPEN' ? 'on' : ''}`} onClick={() => setFilter('OPEN')}>Open only</button>
      </div>
      {shown.length === 0 && <Empty icon="checkCircle">Nothing needs a human right now.</Empty>}
      {shown.map((t) => (
        <article key={t.id} className="card">
          <div className="row space" style={{ marginTop: 0 }}>
            <div className="row" style={{ margin: 0 }}>
              <div className="stat" style={{ padding: 0, border: 0, boxShadow: 'none' }}>
                <div className={`ico ${t.status === 'OPEN' ? 'tone-bad' : 'tone-good'}`}><Icon name="alert" /></div>
              </div>
              <div>
                <strong><Link to={`/requests/${t.requestId}`}>Request #{t.requestId}</Link></strong>
                <div className="muted small">{label(t.reasonCode)} <code className="small">{t.reasonCode}</code> · {when(t.createdAt)}</div>
              </div>
            </div>
            <StatusBadge status={t.status} />
          </div>
          <pre className="brief">{t.brief}</pre>
          <p><strong>Suggested next step:</strong> {t.suggestedAction}</p>
          {t.status === 'OPEN' && user?.role === 'FINANCE' && (
            <button className="primary" onClick={() => resolve(t)}><Icon name="check" size={15} />Mark resolved</button>
          )}
        </article>
      ))}
    </section>
  )
}
