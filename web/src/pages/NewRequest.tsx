import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api } from '../api/client'
import { useUser } from '../components/UserContext'

const SAMPLES = [
  'Need 20 laptops for the new Bangalore hires, 16GB RAM, under ₹15L total, by Jan 20',
  'Need 5 monitors, 27in, budget 1.5 lakh',
  'Buy one 8-GPU server for the ML team, budget Rs 40 lakh, by Jan 15',
  'We need 5 of the usual things asap',
]

export function NewRequest() {
  const { user } = useUser()
  const navigate = useNavigate()
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const submit = async () => {
    if (!user || !text.trim()) return
    setBusy(true)
    setError(null)
    try {
      const r = await api.createRequest(user.id, user.costCenter, text.trim())
      await api.runAgent(r.id)
      navigate(`/requests/${r.id}`)
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
    }
  }

  return (
    <section className="narrow">
      <h1>What do you need to buy?</h1>
      <p className="muted">
        Write it the way you would in Slack. The agent finds suppliers, negotiates, checks company policy and pays
        within your limits, or hands it to a person when it can't.
      </p>
      <textarea
        rows={4}
        value={text}
        placeholder="e.g. Need 20 laptops for new hires, 16GB RAM, under ₹15L, by Jan 20"
        onChange={(e) => setText(e.target.value)}
      />
      <div className="row">
        <button className="primary" disabled={busy || !text.trim() || !user} onClick={submit}>
          {busy ? 'Starting…' : 'Send to agent'}
        </button>
        {user && <span className="muted">Cost center {user.costCenter}</span>}
      </div>
      {error && <p className="error">{error}</p>}
      <h3>Try a sample</h3>
      <ul className="samples">
        {SAMPLES.map((s) => (
          <li key={s}>
            <button className="link" onClick={() => setText(s)}>
              {s}
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}
