import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { inr, when } from '../api/format'
import type { ApprovalTask, PurchaseOrder } from '../api/types'
import { Icon } from '../components/Icon'
import { StatusBadge } from '../components/StatusBadge'
import { useToast } from '../components/Toast'
import { Empty, PageHead, Stat } from '../components/Ui'
import { useUser } from '../components/UserContext'

export function Approvals() {
  const { user } = useUser()
  const toast = useToast()
  const [tasks, setTasks] = useState<ApprovalTask[]>([])
  const [orders, setOrders] = useState<Record<number, PurchaseOrder>>({})
  const [busy, setBusy] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(async () => {
    const [t, o] = await Promise.all([api.approvals(), api.orders()])
    setTasks(t)
    setOrders(Object.fromEntries(o.map((x) => [x.id, x])))
  }, [])

  useEffect(() => {
    load()
    const t = setInterval(load, 5000)
    return () => clearInterval(t)
  }, [load])

  const decide = async (task: ApprovalTask, decision: 'APPROVE' | 'REJECT') => {
    if (!user) return
    setError(null)
    setBusy(task.id)
    try {
      await api.decide(task.id, user.id, decision, decision === 'APPROVE' ? 'Approved' : 'Rejected')
      const amount = inr(orders[task.orderId]?.totalPaise)
      toast(decision === 'APPROVE' ? `Approved ${amount}. The agent will pay now` : `Rejected ${amount}`,
        decision === 'APPROVE' ? 'good' : 'bad')
      await load()
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(null)
    }
  }

  const pending = tasks.filter((t) => t.status === 'PENDING')
  const pendingValue = pending.reduce((s, t) => s + (orders[t.orderId]?.totalPaise ?? 0), 0)

  return (
    <section>
      <PageHead title="Approvals" subtitle="Orders above the auto-approve limit wait here for the requester's manager." />
      <div className="stats">
        <Stat icon="clock" label="Waiting for a decision" value={pending.length} tone="warn" />
        <Stat icon="rupee" label="Value waiting" value={inr(pendingValue)} />
        <Stat icon="checkCircle" label="Approved" value={tasks.filter((t) => t.status === 'APPROVED').length} tone="good" />
      </div>
      {error && <p className="error">{error}</p>}
      {tasks.length === 0 ? (
        <Empty icon="checkCircle">Nothing to approve right now.</Empty>
      ) : (
        <table>
          <thead>
            <tr><th>#</th><th>Order</th><th className="num">Amount</th><th>Requested</th><th>Status</th><th></th></tr>
          </thead>
          <tbody>
            {tasks.map((t) => {
              const o = orders[t.orderId]
              const mine = user?.id === t.approverId
              return (
                <tr key={t.id}>
                  <td className="muted">{t.id}</td>
                  <td>{o ? <Link to={`/requests/${o.requestId}`}>Request #{o.requestId}</Link> : t.orderId}</td>
                  <td className="num"><b>{inr(o?.totalPaise)}</b></td>
                  <td className="muted small">{when(t.createdAt)}</td>
                  <td><StatusBadge status={t.status} /></td>
                  <td>
                    {t.status === 'PENDING' && (mine ? (
                      <div className="row" style={{ margin: 0, justifyContent: 'flex-end' }}>
                        <button className="success" disabled={busy === t.id} onClick={() => decide(t, 'APPROVE')}>
                          <Icon name="check" size={15} />Approve
                        </button>
                        <button className="danger" disabled={busy === t.id} onClick={() => decide(t, 'REJECT')}>
                          <Icon name="x" size={15} />Reject
                        </button>
                      </div>
                    ) : <span className="muted small">Waiting for approver #{t.approverId}</span>)}
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      )}
    </section>
  )
}
