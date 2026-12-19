import { useCallback, useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { api, streamEvents } from '../api/client'
import { inr } from '../api/format'
import type { DecisionEvent, PurchaseRequest, Quote, RequestMessage, Supplier } from '../api/types'
import { StatusBadge } from '../components/StatusBadge'
import { Timeline } from '../components/Timeline'

/** One request: the chat with the agent, the supplier comparison, and the live decision log. */
export function RequestDetail() {
  const id = Number(useParams().id)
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
    refresh()
  }

  if (!request) return <p className="muted">Loading…</p>

  return (
    <section>
      <div className="row space">
        <h1>Request #{request.id}</h1>
        <StatusBadge status={request.status} />
      </div>
      <div className="grid">
        <div>
          <h2>Conversation</h2>
          <div className="chat">
            {messages.map((m) => (
              <div key={m.id} className={`bubble ${m.sender.toLowerCase()}`}>{m.body}</div>
            ))}
          </div>
          {request.status === 'CLARIFYING' && (
            <div className="row">
              <input value={reply} onChange={(e) => setReply(e.target.value)} placeholder="Answer the agent"
                onKeyDown={(e) => e.key === 'Enter' && send()} />
              <button className="primary" onClick={send}>Reply</button>
            </div>
          )}

          <h2>Supplier comparison</h2>
          {quotes.length === 0 ? <p className="muted">No quotes yet.</p> : (
            <table>
              <thead>
                <tr><th>Supplier</th><th>Total</th><th>Delivery</th><th>Rating</th><th>Score</th></tr>
              </thead>
              <tbody>
                {quotes.map((q) => {
                  const s = suppliers[q.supplierId]
                  return (
                    <tr key={q.id} className={q.winner ? 'winner' : ''} title={q.reason}>
                      <td>
                        {s?.name ?? q.supplierId}
                        {s && !s.approved && <span className="badge bad">not approved</span>}
                        {q.winner && <span className="badge good">best</span>}
                      </td>
                      <td>{inr(q.totalPaise)}</td>
                      <td>{q.leadDays} days</td>
                      <td>{s?.rating}</td>
                      <td>{q.score}</td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          )}
          {quotes[0] && <p className="reason">{quotes[0].reason}</p>}
        </div>
        <div>
          <h2>Decision log</h2>
          <Timeline events={events} />
        </div>
      </div>
    </section>
  )
}
