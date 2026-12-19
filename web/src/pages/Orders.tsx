import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { inr, when } from '../api/format'
import type { PurchaseOrder } from '../api/types'
import { StatusBadge } from '../components/StatusBadge'
import { Empty, PageHead, Stat } from '../components/Ui'

const TRACK = ['PAID', 'SHIPPED', 'DELIVERED']

export function Orders() {
  const [orders, setOrders] = useState<PurchaseOrder[]>([])
  useEffect(() => {
    const load = () => api.orders().then(setOrders)
    load()
    const t = setInterval(load, 4000)
    return () => clearInterval(t)
  }, [])

  const placed = orders.filter((o) => TRACK.includes(o.status))
  const spend = placed.reduce((s, o) => s + o.totalPaise, 0)

  return (
    <section>
      <PageHead title="Orders" subtitle="Purchase orders and live delivery tracking. Refreshes every few seconds." />
      <div className="stats">
        <Stat icon="rupee" label="Total spend" value={inr(spend)} />
        <Stat icon="box" label="Orders placed" value={placed.length} tone="info" />
        <Stat icon="truck" label="On the way" value={orders.filter((o) => o.status === 'SHIPPED').length} tone="warn" />
        <Stat icon="checkCircle" label="Delivered" value={orders.filter((o) => o.status === 'DELIVERED').length} tone="good" />
      </div>
      {orders.length === 0 ? (
        <Empty icon="box">No orders yet. They appear here once the agent drafts one.</Empty>
      ) : (
        <table>
          <thead>
            <tr><th>PO</th><th>Request</th><th className="num">Total</th><th>Delivery</th><th>Updated</th><th>Status</th></tr>
          </thead>
          <tbody>
            {orders.map((o) => {
              const step = TRACK.indexOf(o.status)
              return (
                <tr key={o.id}>
                  <td><b>{o.poNumber ?? <span className="muted">Draft #{o.id}</span>}</b></td>
                  <td><Link to={`/requests/${o.requestId}`}>#{o.requestId}</Link></td>
                  <td className="num">{inr(o.totalPaise)}</td>
                  <td>
                    {step >= 0 ? (
                      <div className="mini-steps" title={['Paid', 'Shipped', 'Delivered'][step]}>
                        {TRACK.map((t, i) => <span key={t} className={i <= step ? 'on' : ''} />)}
                      </div>
                    ) : <span className="muted small">not placed</span>}
                  </td>
                  <td className="muted small">{when(o.updatedAt)}</td>
                  <td><StatusBadge status={o.status} /></td>
                </tr>
              )
            })}
          </tbody>
        </table>
      )}
    </section>
  )
}
