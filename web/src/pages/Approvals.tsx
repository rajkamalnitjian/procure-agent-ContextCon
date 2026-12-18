import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { inr } from '../api/format'
import type { ApprovalTask, PurchaseOrder } from '../api/types'
import { StatusBadge } from '../components/StatusBadge'
import { useUser } from '../components/UserContext'

export function Approvals() {
  const { user } = useUser()
  const [tasks, setTasks] = useState<ApprovalTask[]>([])
  const [orders, setOrders] = useState<Record<number, PurchaseOrder>>({})
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(async () => {
    const [t, o] = await Promise.all([api.approvals(), api.orders()])
    setTasks(t)
    setOrders(Object.fromEntries(o.map((x) => [x.id, x])))
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const decide = async (task: ApprovalTask, decision: 'APPROVE' | 'REJECT') => {
    if (!user) return
    setError(null)
    try {
      await api.decide(task.id, user.id, decision, decision === 'APPROVE' ? 'Approved' : 'Rejected')
      load()
    } catch (e) {
      setError((e as Error).message)
    }
  }

  return (
    <section>
      <h1>Approvals</h1>
      <p className="muted">Orders above the auto-approve limit wait here for the requester's manager.</p>
      {error && <p className="error">{error}</p>}
      <table>
        <thead>
          <tr><th>#</th><th>Order</th><th>Amount</th><th>Status</th><th></th></tr>
        </thead>
        <tbody>
          {tasks.map((t) => {
            const o = orders[t.orderId]
            const mine = user?.id === t.approverId
            return (
              <tr key={t.id}>
                <td>{t.id}</td>
                <td>{o ? <Link to={`/requests/${o.requestId}`}>Request #{o.requestId}</Link> : t.orderId}</td>
                <td>{inr(o?.totalPaise)}</td>
                <td><StatusBadge status={t.status} /></td>
                <td>
                  {t.status === 'PENDING' && (mine ? (
                    <div className="row">
                      <button className="primary" onClick={() => decide(t, 'APPROVE')}>Approve</button>
                      <button onClick={() => decide(t, 'REJECT')}>Reject</button>
                    </div>
                  ) : <span className="muted">Waiting for approver #{t.approverId}</span>)}
                </td>
              </tr>
            )
          })}
        </tbody>
      </table>
    </section>
  )
}
