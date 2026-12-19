import { inr, when } from '../api/format'

type Json = Record<string, unknown>

const SOURCE: Record<string, string> = {
  LIVE: 'Crustdata, fetched live',
  CACHE: 'Crustdata, cached from earlier today',
  SNAPSHOT: 'Crustdata snapshot (offline mode)',
}

function parse(payload: string | null): Json | unknown[] | null {
  if (!payload) return null
  try {
    return JSON.parse(payload) as Json | unknown[]
  } catch {
    return null
  }
}

function Source({ p }: { p: Json }) {
  if (!p.source) return null
  return (
    <p className="ev-source">
      Source: {SOURCE[String(p.source)] ?? String(p.source)}
      {p.fetchedAt ? ` · ${when(String(p.fetchedAt))}` : ''}
      {p.query ? <> · query “{String(p.query)}”</> : null}
    </p>
  )
}

function Companies({ p }: { p: Json }) {
  const rows = (p.companies as Json[]) ?? []
  return (
    <>
      <table className="ev-table">
        <thead>
          <tr><th>Company</th><th>Founded</th><th>Staff</th><th>HQ</th><th>Check</th></tr>
        </thead>
        <tbody>
          {rows.map((c, i) => (
            <tr key={i}>
              <td>
                {c.domain ? <a href={`https://${String(c.domain)}`} target="_blank" rel="noreferrer">{String(c.name)}</a> : String(c.name)}
                {c.linkedinUrl ? <> · <a href={String(c.linkedinUrl)} target="_blank" rel="noreferrer">profile</a></> : null}
              </td>
              <td>{c.yearFounded ? String(c.yearFounded) : '—'}</td>
              <td>{c.headcount != null ? String(c.headcount) : '—'}</td>
              <td>{c.headquarters ? String(c.headquarters).split(',').slice(0, 2).join(',') : '—'}</td>
              <td className={c.verified ? 'ev-pass' : 'ev-fail'}>
                {c.verified ? '✓ passed' : `✗ ${((c.problems as string[]) ?? []).join(', ')}`}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <Source p={p} />
    </>
  )
}

function Market({ p }: { p: Json }) {
  const listings = ((p.listings as Json[]) ?? []).slice().sort((a, b) => Number(a.pricePaise) - Number(b.pricePaise))
  return (
    <>
      <ul className="ev-list">
        {listings.map((l, i) => (
          <li key={i}>
            <b>{inr(Number(l.pricePaise))}</b> · <a href={String(l.url)} target="_blank" rel="noreferrer">{String(l.title) || 'listing'}</a>
          </li>
        ))}
      </ul>
      <p className="ev-source">
        Median {Number(p.medianPaise) > 0 ? inr(Number(p.medianPaise)) : '—'} · catalog price {inr(Number(p.catalogPaise))}
        {' '}· {String(p.dropped ?? 0)} used, refurbished or out-of-range listings left out
      </p>
      <Source p={p} />
    </>
  )
}

function Policy({ rules }: { rules: Json[] }) {
  return (
    <ul className="ev-list">
      {rules.map((r, i) => (
        <li key={i} className={r.passed ? 'ev-pass' : 'ev-fail'}>
          {r.passed ? '✓' : '✗'} <b>{String(r.code)}</b> — {String(r.detail ?? r.description ?? '')}
        </li>
      ))}
    </ul>
  )
}

function Plain({ p }: { p: Json }) {
  return (
    <dl className="ev-kv">
      {Object.entries(p).map(([k, v]) => (
        <div key={k}>
          <dt>{k}</dt>
          <dd>{k.toLowerCase().endsWith('paise') && typeof v === 'number' ? inr(v) : typeof v === 'object' ? JSON.stringify(v) : String(v)}</dd>
        </div>
      ))}
    </dl>
  )
}

/** The evidence behind one decision: the facts, sources and rule results it was based on. */
export function Evidence({ type, payload }: { type: string; payload: string | null }) {
  const p = parse(payload)
  if (!p) return null
  if (Array.isArray(p)) return type.startsWith('POLICY') ? <Policy rules={p as Json[]} /> : <Plain p={{ items: p }} />
  if (type === 'SUPPLIERS_DISCOVERED') return <Companies p={p} />
  if (type === 'MARKET_PRICE') return <Market p={p} />
  if (type === 'SUPPLIERS_SCORED') {
    return (
      <p className="ev-source">
        Fixed weights: price 40% · delivery 25% · rating 20% · policy fit 15%. Each supplier's breakdown is in the comparison table
        (hover a row for the reason).
      </p>
    )
  }
  return <Plain p={p} />
}
