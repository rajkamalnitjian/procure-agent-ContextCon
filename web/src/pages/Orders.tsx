import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { inr } from '../api/format'
import type { PurchaseOrder } from '../api/types'
import { StatusBadge } from '../components/StatusBadge'

export function Orders() {
  const [orders, setOrders] = useState<PurchaseOrder[]>([])
  useEffect(() => {
    const load = () => api.orders().then(setOrders)
    load()
    const t = setInterval(load, 5000)
    return () => clearInterval(t)
  }, [])
  return (
    <section>
      <h1>Orders</h1>
      <table>
        <thead>
          <tr><th>PO</th><th>Request</th><th>Total</th><th>Status</th></tr>
        </thead>
        <tbody>
          {orders.map((o) => (
            <tr key={o.id}>
              <td>{o.poNumber ?? `Draft #${o.id}`}</td>
              <td><Link to={`/requests/${o.requestId}`}>#{o.requestId}</Link></td>
              <td>{inr(o.totalPaise)}</td>
              <td><StatusBadge status={o.status} /></td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  )
}
