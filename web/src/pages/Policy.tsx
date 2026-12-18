import { useEffect, useState } from 'react'
import { api } from '../api/client'
import { inr } from '../api/format'
import type { Budget, PolicyRule } from '../api/types'
import { StatusBadge } from '../components/StatusBadge'

/** Read-only view of the rules the policy engine enforces. No LLM is involved in these checks. */
export function Policy() {
  const [rules, setRules] = useState<PolicyRule[]>([])
  const [budgets, setBudgets] = useState<Budget[]>([])
  useEffect(() => {
    api.rules().then(setRules)
    api.budgets().then(setBudgets)
  }, [])
  return (
    <section>
      <h1>Spending policy</h1>
      <p className="muted">
        Checked in code before any payment. The agent can propose; only these rules, a manager or a person can say yes.
      </p>
      <table>
        <thead>
          <tr><th>Rule</th><th>What it checks</th><th>If it fails</th></tr>
        </thead>
        <tbody>
          {rules.map((r) => (
            <tr key={r.id}>
              <td><code>{r.code}</code></td>
              <td>{r.description}</td>
              <td><StatusBadge status={r.outcomeOnFail === 'BLOCK' ? 'BLOCK' : 'NEEDS_APPROVAL'} /></td>
            </tr>
          ))}
        </tbody>
      </table>
      <h2>Budgets</h2>
      <table>
        <thead>
          <tr><th>Cost center</th><th>Month</th><th>Limit</th><th>Spent</th><th>Reserved</th><th>Left</th></tr>
        </thead>
        <tbody>
          {budgets.map((b) => (
            <tr key={b.id}>
              <td>{b.costCenter}</td>
              <td>{b.period}</td>
              <td>{inr(b.limitPaise)}</td>
              <td>{inr(b.spentPaise)}</td>
              <td>{inr(b.reservedPaise)}</td>
              <td>{inr(b.limitPaise - b.spentPaise - b.reservedPaise)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  )
}
