import { useCallback, useEffect, useState } from 'react'
import { api } from '../api/client'
import { inr, time } from '../api/format'
import type { NegotiationView } from '../api/types'
import { Icon } from '../components/Icon'
import { StatusBadge } from '../components/StatusBadge'
import { useToast } from '../components/Toast'
import { Empty, PageHead, Stat } from '../components/Ui'
import { useUser } from '../components/UserContext'

/**
 * Where a supplier answers the agent's offers. The agent waits until a reply is sent here, then continues
 * with the supplier's answer. The backend only returns this supplier's negotiations.
 */
export function SupplierInbox() {
  const { user } = useUser()
  const [waitingOnly, setWaitingOnly] = useState(true)
  const [items, setItems] = useState<NegotiationView[]>([])
  const [all, setAll] = useState<NegotiationView[]>([])

  const load = useCallback(async () => {
    const everything = await api.negotiations()
    setAll(everything)
    setItems(waitingOnly ? everything.filter((v) => v.negotiation.status === 'AWAITING_SUPPLIER') : everything)
  }, [waitingOnly])

  useEffect(() => {
    load()
    const t = setInterval(load, 4000)
    return () => clearInterval(t)
  }, [load])

  const won = all.filter((v) => v.negotiation.status === 'AGREED')
  return (
    <section>
      <PageHead title="Supplier inbox"
        subtitle={<>Signed in as <b>{user?.name}</b>. The buyer's agent pauses after each offer until you reply. Every message is also emailed.</>} />
      <div className="stats">
        <Stat icon="inbox" label="Waiting for your reply" value={all.filter((v) => v.negotiation.status === 'AWAITING_SUPPLIER').length} tone="warn" />
        <Stat icon="checkCircle" label="Deals agreed" value={won.length} tone="good" />
        <Stat icon="rupee" label="Agreed value" value={inr(won.reduce((s, v) => s + (v.negotiation.finalPaise ?? 0), 0))} />
      </div>
      <div className="chips" style={{ marginBottom: '1rem' }}>
        <button className={`chip ${waitingOnly ? 'on' : ''}`} onClick={() => setWaitingOnly(true)}>Waiting for reply</button>
        <button className={`chip ${!waitingOnly ? 'on' : ''}`} onClick={() => setWaitingOnly(false)}>All negotiations</button>
      </div>
      {items.length === 0 && <Empty icon="inbox">No offers {waitingOnly ? 'waiting for a reply' : 'yet'}.</Empty>}
      {items.map((v) => (
        <NegotiationCard key={v.negotiation.id} view={v} onReplied={load} />
      ))}
    </section>
  )
}

function NegotiationCard({ view, onReplied }: { view: NegotiationView; onReplied: () => void }) {
  const toast = useToast()
  const n = view.negotiation
  const lastAgent = [...view.rounds].reverse().find((r) => r.sender === 'AGENT')
  const agentOffers = view.rounds.filter((r) => r.sender === 'AGENT').length
  const waiting = n.status === 'AWAITING_SUPPLIER'
  const [message, setMessage] = useState('')
  const [counter, setCounter] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const offerInr = lastAgent ? Math.round(lastAgent.offerPaise / 100) : 0
  const quoteInr = Math.round(n.startPaise / 100)
  const suggestions = lastAgent ? [
    { label: '+2%', value: Math.round(offerInr * 1.02) },
    { label: '+5%', value: Math.round(offerInr * 1.05) },
    { label: 'Meet halfway', value: Math.round((offerInr + quoteInr) / 2) },
  ].filter((s) => s.value > offerInr) : []
  const discount = lastAgent ? (((n.startPaise - lastAgent.offerPaise) / n.startPaise) * 100).toFixed(1) : '0'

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
      toast(decision === 'ACCEPT' ? `Deal accepted at ${inr(lastAgent?.offerPaise)}`
        : decision === 'COUNTER' ? `Counter-offer of ${inr((counterInr ?? 0) * 100)} sent` : 'Offer rejected',
      decision === 'REJECT' ? 'bad' : 'good')
      onReplied()
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="card">
      <div className="offer">
        <div>
          <div className="row" style={{ margin: 0 }}>
            <b>{view.qty} × {view.item}</b>
            <StatusBadge status={n.status} />
          </div>
          <div className="muted small" style={{ marginTop: 4 }}>
            {view.sku} · quoted {inr(n.startPaise)} · {view.leadDays} days · terms {view.paymentTerms} · buyer request #{n.requestId}
          </div>
        </div>
        {lastAgent && (
          <div style={{ textAlign: 'right' }}>
            <div className="muted small">Buyer's latest offer</div>
            <div className="price">{inr(lastAgent.offerPaise)}</div>
            <div className="muted small">{discount}% below your quote · round {agentOffers} of 3</div>
          </div>
        )}
      </div>

      <div className="chat" style={{ margin: '1rem 0 0' }}>
        {view.rounds.map((r) => (
          <div key={r.id} className={`bubble ${r.sender === 'SUPPLIER' ? 'user' : 'agent'}`}>
            <div className="meta">
              {r.sender === 'AGENT' ? 'Buyer agent' : 'You'} · round {r.roundNo} · {time(r.createdAt)}
            </div>
            <b>{inr(r.offerPaise)}</b>
            {r.message && <div>{r.message}</div>}
          </div>
        ))}
      </div>

      {waiting && lastAgent && (
        <div className="reply-box">
          <textarea rows={2} placeholder="Message to the buyer (optional)" value={message}
            onChange={(e) => setMessage(e.target.value)} />
          <div className="row">
            <button className="success" disabled={busy} onClick={() => send('ACCEPT')}>
              <Icon name="check" size={15} />Accept {inr(lastAgent.offerPaise)}
            </button>
            <span className="muted small">or counter:</span>
            {suggestions.map((s) => (
              <button key={s.label} className="chip" onClick={() => setCounter(String(s.value))}>
                {s.label} · {inr(s.value * 100)}
              </button>
            ))}
          </div>
          <div className="row">
            <input placeholder="Counter price, e.g. 1120000" value={counter} onChange={(e) => setCounter(e.target.value)}
              style={{ maxWidth: '14rem' }} />
            <button className="primary" disabled={busy} onClick={() => send('COUNTER')}>
              <Icon name="send" size={15} />{agentOffers >= 3 ? 'Send final offer' : 'Counter'}
            </button>
            <button className="danger" disabled={busy} onClick={() => send('REJECT')}>Reject</button>
          </div>
          {error && <p className="error">{error}</p>}
        </div>
      )}
    </div>
  )
}
