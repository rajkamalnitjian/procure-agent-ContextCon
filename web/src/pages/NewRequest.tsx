import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api } from '../api/client'
import { Icon, type IconName } from '../components/Icon'
import { useToast } from '../components/Toast'
import { useUser } from '../components/UserContext'

const SAMPLES: { text: string; hint: string }[] = [
  { text: 'Need 20 laptops for the new Bangalore hires, 16GB RAM, under ₹15L total, by Jan 20', hint: 'Needs manager approval' },
  { text: 'Need 5 monitors, 27in, budget 1.5 lakh', hint: 'Within limits: auto-approved' },
  { text: 'Buy one 8-GPU server for the ML team, budget Rs 40 lakh, by Jan 15', hint: 'Unvetted vendor: blocked' },
  { text: 'We need 5 of the usual things asap', hint: 'Vague: agent asks first' },
]

const HOW: { icon: IconName; title: string; text: string }[] = [
  { icon: 'store', title: 'Sources', text: 'Scores every supplier on price, speed, rating and policy fit.' },
  { icon: 'rupee', title: 'Negotiates', text: 'Makes offers; suppliers accept, counter or reject.' },
  { icon: 'shield', title: 'Checks policy', text: 'Hard limits in code. Big orders go to your manager.' },
  { icon: 'card', title: 'Pays safely', text: 'A single-use card capped at the approved amount.' },
]

export function NewRequest() {
  const { user } = useUser()
  const toast = useToast()
  const navigate = useNavigate()
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const submit = async () => {
    if (!user || !text.trim() || busy) return
    setBusy(true)
    setError(null)
    try {
      const r = await api.createRequest(user.id, user.costCenter, text.trim())
      await api.runAgent(r.id)
      toast(`Request #${r.id} sent to the agent`, 'info')
      navigate(`/requests/${r.id}`)
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
    }
  }

  return (
    <section className="narrow">
      <div className="hero">
        <h1>What do you need to buy?</h1>
        <p className="muted">
          Write it the way you would in Slack. The agent finds suppliers, negotiates, checks company policy and pays
          within your limits, or hands it to a person when it can't.
        </p>
        <textarea
          rows={4}
          value={text}
          autoFocus
          placeholder="e.g. Need 20 laptops for new hires, 16GB RAM, under ₹15L, by Jan 20"
          onChange={(e) => setText(e.target.value)}
          onKeyDown={(e) => (e.metaKey || e.ctrlKey) && e.key === 'Enter' && submit()}
        />
        <div className="row space">
          <span className="muted small">
            {user && <>Cost center <b>{user.costCenter}</b> · </>}<span className="kbd">⌘</span> <span className="kbd">Enter</span> to send
          </span>
          <button className="primary lg" disabled={busy || !text.trim() || !user} onClick={submit}>
            <Icon name="send" size={16} />
            {busy ? 'Starting…' : 'Send to agent'}
          </button>
        </div>
        {error && <p className="error">{error}</p>}
      </div>

      <h3>Try a sample</h3>
      <div className="samples">
        {SAMPLES.map((s) => (
          <button key={s.text} className="sample" onClick={() => setText(s.text)}>
            <Icon name="sparkle" size={15} />
            <span>
              {s.text}
              <span className="muted small" style={{ display: 'block', marginTop: 4 }}>{s.hint}</span>
            </span>
          </button>
        ))}
      </div>

      <div className="how">
        {HOW.map((h) => (
          <div key={h.title}>
            <div className="stat" style={{ padding: 0, border: 0, boxShadow: 'none', background: 'none' }}>
              <div className="ico tone-accent"><Icon name={h.icon} /></div>
            </div>
            <b>{h.title}</b>
            {h.text}
          </div>
        ))}
      </div>
    </section>
  )
}
