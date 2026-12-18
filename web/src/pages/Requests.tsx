import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { inr } from '../api/format'
import type { PurchaseRequest } from '../api/types'
import { StatusBadge } from '../components/StatusBadge'

export function Requests() {
  const [rows, setRows] = useState<PurchaseRequest[]>([])
  useEffect(() => {
    api.requests().then(setRows)
  }, [])
  return (
    <section>
      <h1>Requests</h1>
      <table>
        <thead>
          <tr><th>#</th><th>Request</th><th>Cost center</th><th>Budget</th><th>Status</th></tr>
        </thead>
        <tbody>
          {rows.map((r) => (
            <tr key={r.id}>
              <td>{r.id}</td>
              <td><Link to={`/requests/${r.id}`}>{r.rawText}</Link></td>
              <td>{r.costCenter}</td>
              <td>{inr(r.budgetPaise)}</td>
              <td><StatusBadge status={r.status} /></td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  )
}
