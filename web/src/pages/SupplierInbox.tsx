import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { inr, time } from '../api/format'
import type { NegotiationView, Supplier } from '../api/types'
import { StatusBadge } from '../components/StatusBadge'

/**
 * Where a person answers the agent's offers on behalf of a supplier. The agent waits until a reply
 * is sent here, then continues with the supplier's answer.
 */
export function SupplierInbox() {
  const [suppliers, setSuppliers] = useState<Supplier[]>([])
  const [supplierId, setSupplierId] = useState<number | null>(null)
  const [waitingOnly, setWaitingOnly] = useState(true)
  const [items, setItems] = useState<NegotiationView[]>([])

  useEffect(() => {
    api.suppliers().then(setSuppliers)
  }, [])

  const load = useCallback(async () => {
    setItems(await api.negotiations(supplierId ?? undefined, waitingOnly ? 'AWAITING_SUPPLIER' : undefined))
  }, [supplierId, waitingOnly])

  useEffect(() => {
    load()
    const t = setInterval(load, 4000)
    return () => clearInterval(t)
  }, [load])

  return (
    <section>
      <h1>Supplier inbox</h1>
      <p className="muted">
        Answer the agent's offers as the supplier. The agent pauses after each offer and continues once you reply.
        Every offer and reply is also emailed (see Mailpit at localhost:8025).
      </p>
      <div className="row">
        <label className="row">
          Supplier
          <select value={supplierId ?? ''} onChange={(e) => setSupplierId(e.target.value ? Number(e.target.value) : null)}>
            <option value="">All suppliers</option>
            {suppliers.map((s) => (
              <option key={s.id} value={s.id}>{s.name}</option>
            ))}
          </select>
        </label>
        <label className="row">
          <input type="checkbox" checked={waitingOnly} onChange={(e) => setWaitingOnly(e.target.checked)} style={{ width: 'auto' }} />
          Only offers waiting for a reply
        </label>
      </div>
      {items.length === 0 && <p className="muted">No offers {waitingOnly ? 'waiting for a reply' : 'yet'}.</p>}
      {items.map((v) => (
        <NegotiationCard key={v.negotiation.id} view={v} onReplied={load} />
      ))}
    </section>
  )
}

function NegotiationCard({ view, onReplied }: { view: NegotiationView; onReplied: () => void }) {
  const n = view.negotiation
  const lastAgent = [...view.rounds].reverse().find((r) => r.sender === 'AGENT')
  const agentOffers = view.rounds.filter((r) => r.sender === 'AGENT').length
  const waiting = n.status === 'AWAITING_SUPPLIER'
  const [message, setMessage] = useState('')
  const [counter, setCounter] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const send = async (decision: 'ACCEPT' | 'COUNTER' | 'REJECT') => {
    setError(null)
    const counterInr = decision === 'COUNTER' ? Number(counter.replace(/[^0-9]/g, '')) : null
    if (decision === 'COUNTER' && !counterInr) {
      setError('Enter your counter price in rupees')
      return
    }
    setBusy(true)
    try {
      await api.supplierReply(n.id, decision, counterInr, message)
      setMessage('')
      setCounter('')
      onReplied()
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="card">
      <div className="row space">
        <div>
          <b>{view.supplierName}</b> <span className="muted">({view.supplierEmail})</span>
          <div>
            {view.qty} x {view.item} <span className="muted">{view.sku}</span>
          </div>
          <div className="muted">
            Quoted {inr(n.startPaise)} · {view.leadDays} days · terms {view.paymentTerms} ·{' '}
            <Link to={`/requests/${n.requestId}`}>Request #{n.requestId}</Link>
          </div>
        </div>
        <StatusBadge status={n.status} />
      </div>

      <div className="chat" style={{ margin: '0.75rem 0' }}>
        {view.rounds.map((r) => (
          <div key={r.id} className={`bubble ${r.sender === 'SUPPLIER' ? 'user' : 'agent'}`}>
            <div style={{ fontSize: '0.75rem', opacity: 0.8 }}>
              {r.sender === 'AGENT' ? 'Agent' : view.supplierName} · round {r.roundNo} · {time(r.createdAt)}
            </div>
            <b>{inr(r.offerPaise)}</b>
            {r.message && <div>{r.message}</div>}
          </div>
        ))}
      </div>

      {waiting && lastAgent && (
        <div>
          <textarea
            rows={2}
            placeholder="Message to the buyer (optional)"
            value={message}
            onChange={(e) => setMessage(e.target.value)}
          />
          <div className="row">
            <button className="primary" disabled={busy} onClick={() => send('ACCEPT')}>
              Accept {inr(lastAgent.offerPaise)}
            </button>
            <input
              placeholder="Counter price, e.g. 1120000"
              value={counter}
              onChange={(e) => setCounter(e.target.value)}
              style={{ maxWidth: '14rem' }}
            />
            <button disabled={busy} onClick={() => send('COUNTER')}>
              {agentOffers >= 3 ? 'Send final offer' : 'Counter'}
            </button>
            <button disabled={busy} onClick={() => send('REJECT')}>Reject</button>
          </div>
          {error && <p className="error">{error}</p>}
        </div>
      )}
    </div>
  )
}
