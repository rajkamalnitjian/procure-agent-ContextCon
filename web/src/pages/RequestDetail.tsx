import { Markdown } from '../components/Markdown'
import { useCallback, useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { api, streamEvents } from '../api/client'
import { inr, when } from '../api/format'
import type { DecisionEvent, PurchaseRequest, Quote, RequestMessage, Supplier } from '../api/types'
import { Icon } from '../components/Icon'
import { StatusBadge } from '../components/StatusBadge'
import { Stepper } from '../components/Stepper'
import { Timeline } from '../components/Timeline'
import { useToast } from '../components/Toast'

const WORKING = ['SUBMITTED', 'SOURCING', 'NEGOTIATING', 'POLICY_CHECK', 'PAYING']

/** One request: progress, the chat with the agent, the supplier comparison, and the live decision log. */
export function RequestDetail() {
  const id = Number(useParams().id)
  const toast = useToast()
  const [request, setRequest] = useState<PurchaseRequest | null>(null)
  const [messages, setMessages] = useState<RequestMessage[]>([])
  const [quotes, setQuotes] = useState<Quote[]>([])
  const [suppliers, setSuppliers] = useState<Record<number, Supplier>>({})
  const [events, setEvents] = useState<DecisionEvent[]>([])
  const [reply, setReply] = useState('')

  const refresh = useCallback(async () => {
    const [r, m, q] = await Promise.all([api.request(id), api.messages(id), api.quotes(id)])
    setRequest(r)
    setMessages(m)
    setQuotes(q)
  }, [id])

  useEffect(() => {
    api.suppliers().then((list) => setSuppliers(Object.fromEntries(list.map((s) => [s.id, s]))))
    // Merge by id: the first load and the live stream can each carry events the other missed.
    const merge = (incoming: DecisionEvent[]) =>
      setEvents((prev) => {
        const byId = new Map(prev.map((e) => [e.id, e]))
        incoming.forEach((e) => byId.set(e.id, e))
        return [...byId.values()].sort((a, b) => a.id - b.id)
      })
    const close = streamEvents(id, (e) => {
      merge([e])
      // An event may have been written between the first load and the stream opening; reload to catch it.
      api.events(id).then(merge)
      refresh()
    })
    api.events(id).then(merge)
    refresh()
    return close
  }, [id, refresh])

  const send = async () => {
    if (!reply.trim()) return
    await api.reply(id, reply.trim())
    setReply('')
    toast('Answer sent. The agent is continuing', 'info')
    refresh()
  }

  if (!request) return <p className="muted">Loading…</p>

  const working = WORKING.includes(request.status)
  const negotiating = request.status === 'NEGOTIATING' && events.at(-1)?.type === 'NEGOTIATION_OFFER'
  const best = quotes.reduce((m, q) => Math.max(m, Number(q.score) || 0), 0) || 100

  return (
    <section>
      <div className="row space">
        <div>
          <span className="muted small">Request #{request.id} · {request.costCenter} · {when(request.createdAt)}</span>
          <h1 style={{ marginTop: 4 }}>{request.rawText.length > 80 ? request.rawText.slice(0, 77) + '…' : request.rawText}</h1>
        </div>
        <StatusBadge status={request.status} />
      </div>

      <Stepper status={request.status} events={events} />

      <div className="grid">
        <div>
          <div className="panel">
            <div className="row space" style={{ margin: 0 }}>
              <h2 style={{ margin: 0 }}>Conversation</h2>
              {working && !negotiating && <span className="live"><i />Agent is working</span>}
              {negotiating && <span className="live"><i />Waiting for the supplier</span>}
            </div>
            <div className="chat" style={{ marginTop: '0.9rem' }}>
              {messages.map((m) => (
                <div key={m.id} className={`bubble ${m.sender.toLowerCase()}`}><Markdown text={m.body} /></div>
              ))}
              {working && !negotiating && (
                <div className="bubble agent typing" aria-label="Agent is typing"><i /><i /><i /></div>
              )}
            </div>
            {request.status === 'CLARIFYING' && (
              <div className="composer">
                <input value={reply} onChange={(e) => setReply(e.target.value)} placeholder="Answer the agent"
                  onKeyDown={(e) => e.key === 'Enter' && send()} autoFocus />
                <button className="primary" onClick={send}><Icon name="send" size={15} />Reply</button>
              </div>
            )}
          </div>

          <h2>Supplier comparison</h2>
          {quotes.length === 0 ? <p className="muted">No quotes yet.</p> : (
            <table>
              <thead>
                <tr><th>Supplier</th><th className="num">Total</th><th>Delivery</th><th>Rating</th><th>Score</th></tr>
              </thead>
              <tbody>
                {quotes.map((q) => {
                  const s = suppliers[q.supplierId]
                  return (
                    <tr key={q.id} className={q.winner ? 'winner' : ''} title={q.reason}>
                      <td>
                        <b>{s?.name ?? q.supplierId}</b>
                        {s?.source === 'CRUSTDATA' && s.approved && (
                          <span className="badge good" title={s.verificationNote ?? ''}>Crustdata ✓</span>
                        )}
                        {s?.domain && <div className="small muted"><a href={`https://${s.domain}`} target="_blank" rel="noreferrer">{s.domain}</a>{s.yearFounded ? ` · since ${s.yearFounded}` : ''}{s.headcount != null ? ` · ${s.headcount} staff` : ''}</div>}
                        {s && !s.approved && <span className="badge bad">not approved</span>}
                        {q.winner && <span className="badge good">best</span>}
                      </td>
                      <td className="num">{inr(q.totalPaise)}</td>
                      <td>{q.leadDays} days</td>
                      <td>★ {s?.rating}</td>
                      <td>
                        <div className="row" style={{ margin: 0, flexWrap: 'nowrap' }}>
                          <div className="bar" style={{ minWidth: 70 }}>
                            <span className="score" style={{ width: `${(Number(q.score) / best) * 100}%` }} />
                          </div>
                          <span className="small">{q.score}</span>
                        </div>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          )}
          {quotes[0] && <p className="reason">{quotes[0].reason}</p>}
        </div>
        <div className="panel">
          <div className="row space" style={{ margin: '0 0 1rem' }}>
            <h2 style={{ margin: 0 }}>Decision log</h2>
            <span className="muted small">{events.length} steps · live</span>
          </div>
          <Timeline events={events} />
        </div>
      </div>
    </section>
  )
}
