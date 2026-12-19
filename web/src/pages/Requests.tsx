import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api } from '../api/client'
import { inr, when } from '../api/format'
import type { PurchaseRequest } from '../api/types'
import { StatusBadge } from '../components/StatusBadge'
import { Empty, PageHead, Stat } from '../components/Ui'

const ACTIVE = ['SUBMITTED', 'CLARIFYING', 'SOURCING', 'NEGOTIATING', 'POLICY_CHECK', 'PAYING']
const FILTERS: { key: string; label: string; match: (s: string) => boolean }[] = [
  { key: 'all', label: 'All', match: () => true },
  { key: 'active', label: 'In progress', match: (s) => ACTIVE.includes(s) },
  { key: 'approval', label: 'Awaiting approval', match: (s) => s === 'AWAITING_APPROVAL' },
  { key: 'done', label: 'Ordered', match: (s) => s === 'ORDER_PLACED' || s === 'DELIVERED' },
  { key: 'stopped', label: 'Escalated or cancelled', match: (s) => s === 'ESCALATED' || s === 'CANCELLED' },
]

export function Requests() {
  const navigate = useNavigate()
  const [rows, setRows] = useState<PurchaseRequest[]>([])
  const [query, setQuery] = useState('')
  const [filter, setFilter] = useState('all')

  useEffect(() => {
    const load = () => api.requests().then(setRows)
    load()
    const t = setInterval(load, 5000)
    return () => clearInterval(t)
  }, [])

  const shown = useMemo(() => {
    const f = FILTERS.find((x) => x.key === filter)!
    const q = query.trim().toLowerCase()
    return rows.filter((r) => f.match(r.status) && (!q || r.rawText.toLowerCase().includes(q) || String(r.id) === q))
  }, [rows, query, filter])

  const count = (key: string) => rows.filter((r) => FILTERS.find((f) => f.key === key)!.match(r.status)).length

  return (
    <section>
      <PageHead title="Requests" subtitle="Every purchase request you can see, live." />
      <div className="stats">
        <Stat icon="list" label="Total requests" value={rows.length} />
        <Stat icon="sparkle" label="Agent working" value={count('active')} tone="info" />
        <Stat icon="clock" label="Awaiting approval" value={count('approval')} tone="warn" />
        <Stat icon="box" label="Ordered" value={count('done')} tone="good" />
      </div>
      <div className="row space" style={{ marginBottom: '1rem' }}>
        <div className="chips">
          {FILTERS.map((f) => (
            <button key={f.key} className={`chip ${filter === f.key ? 'on' : ''}`} onClick={() => setFilter(f.key)}>
              {f.label}
            </button>
          ))}
        </div>
        <input style={{ maxWidth: 260 }} placeholder="Search requests" value={query} onChange={(e) => setQuery(e.target.value)} />
      </div>
      {shown.length === 0 ? (
        <Empty icon="inbox">No requests match.</Empty>
      ) : (
        <table>
          <thead>
            <tr><th>#</th><th>Request</th><th>Cost center</th><th className="num">Budget</th><th>Created</th><th>Status</th></tr>
          </thead>
          <tbody>
            {shown.map((r) => (
              <tr key={r.id} className="clickable" onClick={() => navigate(`/requests/${r.id}`)}>
                <td className="muted">{r.id}</td>
                <td><span className="truncate">{r.rawText}</span></td>
                <td>{r.costCenter}</td>
                <td className="num">{inr(r.budgetPaise)}</td>
                <td className="muted small">{when(r.createdAt)}</td>
                <td><StatusBadge status={r.status} /></td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  )
}
