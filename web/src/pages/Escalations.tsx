import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { label, when } from '../api/format'
import type { EscalationTicket } from '../api/types'
import { Icon } from '../components/Icon'
import { Markdown } from '../components/Markdown'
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

  const [notes, setNotes] = useState<Record<number, string>>({})
  const [busy, setBusy] = useState<number | null>(null)
  const canResolve = user?.role === 'FINANCE' || user?.role === 'MANAGER'

  const resolve = async (t: EscalationTicket, action: 'RESUME' | 'CANCEL' | 'CLOSE') => {
    const note = (notes[t.id] ?? '').trim()
    if (action === 'RESUME' && !note) {
      toast('Write what the agent should do differently before sending it back')
      return
    }
    setBusy(t.id)
    try {
      await api.resolveEscalation(t.id, action, note)
      toast(action === 'RESUME' ? `Request #${t.requestId} sent back to the agent`
        : action === 'CANCEL' ? `Request #${t.requestId} cancelled`
        : `Escalation for request #${t.requestId} closed`)
      load()
    } catch (err) {
      toast(err instanceof Error ? err.message : 'Could not resolve the escalation')
    } finally {
      setBusy(null)
    }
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
          <Markdown className="brief" text={t.brief} />
          <p><strong>Suggested next step:</strong> {t.suggestedAction}</p>
          {t.status === 'OPEN' && canResolve && (
            <div className="resolve-box">
              <textarea
                aria-label="Resolution note"
                placeholder="Decision or guidance, e.g. 'Approved as a gift purchase: buy from a local vendor, cap Rs 10,000'"
                value={notes[t.id] ?? ''}
                onChange={(e) => setNotes({ ...notes, [t.id]: e.target.value })}
              />
              <div className="actions">
                <button className="primary" disabled={busy === t.id} onClick={() => resolve(t, 'RESUME')}
                  title="Re-run the agent with your note as guidance">
                  <Icon name="send" size={15} />Send back to agent
                </button>
                <button className="danger" disabled={busy === t.id} onClick={() => resolve(t, 'CANCEL')}
                  title="Cancel the purchase request and tell the requester">
                  Cancel request
                </button>
                <button disabled={busy === t.id} onClick={() => resolve(t, 'CLOSE')}
                  title="You will handle it outside the agent">
                  <Icon name="check" size={15} />Mark resolved
                </button>
              </div>
            </div>
          )}
          {t.status === 'OPEN' && !canResolve && (
            <p className="muted small">A manager or finance resolves escalations.</p>
          )}
          {t.status === 'RESOLVED' && (
            <div className="resolution">
              <strong>{t.resolution === 'RESUME' ? 'Sent back to the agent' : t.resolution === 'CANCEL'
                ? 'Request cancelled' : 'Resolved'}</strong>
              {t.resolvedBy && <> by {t.resolvedBy}</>}
              {t.resolvedAt && <span className="muted"> · {when(t.resolvedAt)}</span>}
              {t.resolutionNote && <div>{t.resolutionNote}</div>}
            </div>
          )}
        </article>
      ))}
    </section>
  )
}
