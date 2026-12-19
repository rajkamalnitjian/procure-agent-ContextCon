import { useEffect, useState } from 'react'
import { api } from '../api/client'
import { inr } from '../api/format'
import type { Budget, PolicyRule } from '../api/types'
import { StatusBadge } from '../components/StatusBadge'
import { PageHead, Stat } from '../components/Ui'

/** Read-only view of the rules the policy engine enforces. No LLM is involved in these checks. */
export function Policy() {
  const [rules, setRules] = useState<PolicyRule[]>([])
  const [budgets, setBudgets] = useState<Budget[]>([])
  useEffect(() => {
    api.rules().then(setRules)
    api.budgets().then(setBudgets)
  }, [])
  const blocking = rules.filter((r) => r.outcomeOnFail === 'BLOCK').length
  return (
    <section>
      <PageHead title="Spending policy"
        subtitle="Checked in code before any payment. The agent can propose; only these rules, a manager or a person can say yes." />
      <div className="stats">
        <Stat icon="shield" label="Rules enforced" value={rules.length} />
        <Stat icon="x" label="Hard blocks" value={blocking} tone="bad" />
        <Stat icon="clock" label="Need approval" value={rules.length - blocking} tone="warn" />
      </div>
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
          <tr><th>Cost center</th><th>Month</th><th className="num">Limit</th><th>Used</th><th className="num">Left</th></tr>
        </thead>
        <tbody>
          {budgets.map((b) => {
            const left = b.limitPaise - b.spentPaise - b.reservedPaise
            const pct = (v: number) => `${Math.min(100, (v / b.limitPaise) * 100)}%`
            return (
              <tr key={b.id}>
                <td><b>{b.costCenter}</b></td>
                <td>{b.period}</td>
                <td className="num">{inr(b.limitPaise)}</td>
                <td style={{ minWidth: 220 }}>
                  <div className="bar" title={`Spent ${inr(b.spentPaise)}, reserved ${inr(b.reservedPaise)}`}>
                    <span className="spent" style={{ width: pct(b.spentPaise) }} />
                    <span className="reserved" style={{ width: pct(b.reservedPaise) }} />
                  </div>
                  <div className="muted small" style={{ marginTop: 4 }}>
                    {inr(b.spentPaise)} spent · {inr(b.reservedPaise)} reserved
                  </div>
                </td>
                <td className="num"><b>{inr(left)}</b></td>
              </tr>
            )
          })}
        </tbody>
      </table>
      <div className="legend"><span><i style={{ background: 'var(--accent)' }} />Spent</span>
        <span><i style={{ background: '#a5b4fc' }} />Reserved for approved orders</span></div>
    </section>
  )
}
