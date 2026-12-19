import { useCallback, useState, type FormEvent, type ReactNode } from 'react'
import { Link, Navigate, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import { homeFor } from '../auth/access'
import { GoogleButton, googleProfile } from '../components/GoogleButton'
import { Icon } from '../components/Icon'
import { useUser } from '../components/UserContext'

/** Seeded demo accounts (V2 and V5 seeds). They all share the demo password. */
const DEMO = [
  { email: 'arjun@acme.test', name: 'Arjun Rao', role: 'Requester' },
  { email: 'meera@acme.test', name: 'Meera Iyer', role: 'Manager' },
  { email: 'kavya@acme.test', name: 'Kavya Shah', role: 'Finance' },
  { email: 'deals@quickship.test', name: 'Priya, QuickShip', role: 'Supplier' },
]
const DEMO_PASSWORD = 'demo1234'

function Shell({ children }: { children: ReactNode }) {
  return (
    <div className="auth">
      <aside className="auth-brand">
        <div className="brand">
          <span className="brand-mark"><Icon name="sparkle" size={16} /></span>
          ProcureAgent
        </div>
        <div className="auth-pitch">
          <h2>Buy what your team needs. Stay inside every limit.</h2>
          <p>Describe a purchase in plain words. The agent sources quotes, negotiates, checks policy and pays with a capped card.</p>
          <ul>
            <li><Icon name="search" size={16} /> Compares suppliers on price, delivery and rating</li>
            <li><Icon name="shield" size={16} /> Hard spending limits and approval rules on every order</li>
            <li><Icon name="card" size={16} /> Single-use virtual cards, capped at the agreed amount</li>
          </ul>
        </div>
        <div className="auth-foot">
          <Icon name="lock" size={14} /> Every action is written to an audit log
        </div>
      </aside>
      <main className="auth-main">
        <div className="auth-card">{children}</div>
      </main>
    </div>
  )
}

function PasswordInput({ id, value, onChange, autoComplete }: {
  id: string; value: string; onChange: (v: string) => void; autoComplete: string
}) {
  const [show, setShow] = useState(false)
  return (
    <div className="input-icon">
      <input id={id} type={show ? 'text' : 'password'} value={value} autoComplete={autoComplete} required
        onChange={(e) => onChange(e.target.value)} />
      <button type="button" className="peek" onClick={() => setShow(!show)}
        aria-label={show ? 'Hide password' : 'Show password'}>
        <Icon name={show ? 'eyeOff' : 'eye'} size={16} />
      </button>
    </div>
  )
}

export function SignIn() {
  const { user, signIn } = useUser()
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  if (user) return <Navigate to={homeFor(user.role)} replace />

  const go = async (e: string, p: string) => {
    setBusy(true)
    setError('')
    try {
      const s = await api.login(e, p)
      signIn(s)
      const next = params.get('next')
      navigate(next && next.startsWith('/') ? next : homeFor(s.user.role), { replace: true })
    } catch (err) {
      setError((err as Error).message)
      setBusy(false)
    }
  }

  const submit = (e: FormEvent) => {
    e.preventDefault()
    go(email, password)
  }

  const withGoogle = async (credential: string) => {
    setBusy(true)
    setError('')
    try {
      const s = await api.google(credential)
      signIn(s)
      const next = params.get('next')
      navigate(next && next.startsWith('/') ? next : homeFor(s.user.role), { replace: true })
    } catch (err) {
      if ((err as Error).message === 'NEEDS_SIGNUP') {
        navigate('/signup', { state: { credential } })
      } else {
        setError((err as Error).message)
        setBusy(false)
      }
    }
  }

  return (
    <Shell>
      <h1>Welcome back</h1>
      <p className="muted">Sign in to your ProcureAgent workspace.</p>
      {error && <div className="auth-error" role="alert"><Icon name="alert" size={16} /> {error}</div>}
      <GoogleButton onCredential={withGoogle} onError={setError} />
      <div className="or"><span>or sign in with email</span></div>
      <form onSubmit={submit} className="auth-form">
        <label htmlFor="email">Work email</label>
        <input id="email" type="email" value={email} autoComplete="username" required autoFocus
          placeholder="you@company.com" onChange={(e) => setEmail(e.target.value)} />
        <label htmlFor="password">Password</label>
        <PasswordInput id="password" value={password} onChange={setPassword} autoComplete="current-password" />
        <button className="primary lg block" disabled={busy}>
          {busy ? <><span className="spinner" /> Signing in…</> : 'Sign in'}
        </button>
      </form>
      <p className="auth-switch">New to ProcureAgent? <Link to="/signup">Create an account</Link></p>

      <div className="demo">
        <div className="demo-head"><span>Demo accounts</span><span className="muted">password <code>{DEMO_PASSWORD}</code></span></div>
        <div className="demo-list">
          {DEMO.map((d) => (
            <button key={d.email} type="button" className="demo-item" disabled={busy}
              onClick={() => { setEmail(d.email); setPassword(DEMO_PASSWORD); go(d.email, DEMO_PASSWORD) }}>
              <b>{d.name}</b><span>{d.role}</span>
            </button>
          ))}
        </div>
      </div>
    </Shell>
  )
}

function strength(p: string): { score: number; label: string } {
  let score = 0
  if (p.length >= 8) score++
  if (p.length >= 12) score++
  if (/[A-Z]/.test(p) && /[a-z]/.test(p)) score++
  if (/\d/.test(p) && /[^A-Za-z0-9]/.test(p)) score++
  return { score, label: ['Too short', 'Weak', 'Fair', 'Good', 'Strong'][score] }
}

export function SignUp() {
  const { user, signIn } = useUser()
  const navigate = useNavigate()
  // Set when Google sign-in found no account: only the team is still needed.
  const credential = (useLocation().state as { credential?: string } | null)?.credential
  const profile = credential ? googleProfile(credential) : null
  const [name, setName] = useState(profile?.name ?? '')
  const [email, setEmail] = useState(profile?.email ?? '')
  const [password, setPassword] = useState('')
  const [costCenter, setCostCenter] = useState('ENG')
  const [agree, setAgree] = useState(false)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const onGoogleError = useCallback((m: string) => setError(m), [])
  if (user) return <Navigate to={homeFor(user.role)} replace />
  const s = strength(password)

  const finishGoogle = async (cred: string) => {
    setBusy(true)
    setError('')
    try {
      signIn(await api.google(cred, costCenter))
      navigate('/new', { replace: true })
    } catch (err) {
      setError((err as Error).message === 'NEEDS_SIGNUP' ? 'Choose your team to finish.' : (err as Error).message)
      setBusy(false)
    }
  }

  if (credential && profile) {
    return (
      <Shell>
        <h1>One last step</h1>
        <p className="muted">You're signing up with Google as <b>{profile.email}</b>. Pick your team so the right manager approves your orders.</p>
        {error && <div className="auth-error" role="alert"><Icon name="alert" size={16} /> {error}</div>}
        <form className="auth-form" onSubmit={(e) => { e.preventDefault(); finishGoogle(credential) }}>
          <label htmlFor="team">Team</label>
          <select id="team" value={costCenter} onChange={(e) => setCostCenter(e.target.value)}>
            <option value="ENG">Engineering (ENG)</option>
            <option value="OPS">Operations (OPS)</option>
          </select>
          <label className="check">
            <input type="checkbox" checked={agree} onChange={(e) => setAgree(e.target.checked)} required />
            I agree to follow my company's purchasing policy.
          </label>
          <button className="primary lg block" disabled={busy || !agree}>
            {busy ? <><span className="spinner" /> Creating account…</> : 'Create account'}
          </button>
        </form>
        <p className="auth-switch"><Link to="/signup" replace>Use email instead</Link></p>
      </Shell>
    )
  }

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (password.length < 8) return setError('Use at least 8 characters for your password.')
    setBusy(true)
    setError('')
    try {
      const session = await api.signup(name, email, password, costCenter)
      signIn(session)
      navigate('/new', { replace: true })
    } catch (err) {
      setError((err as Error).message)
      setBusy(false)
    }
  }

  return (
    <Shell>
      <h1>Create your account</h1>
      <p className="muted">You'll join as a requester. Your team's manager approves larger orders.</p>
      {error && <div className="auth-error" role="alert"><Icon name="alert" size={16} /> {error}</div>}
      <GoogleButton onCredential={(c) => navigate('/signup', { state: { credential: c } })} onError={onGoogleError} />
      <div className="or"><span>or sign up with email</span></div>
      <form onSubmit={submit} className="auth-form">
        <label htmlFor="name">Full name</label>
        <input id="name" value={name} autoComplete="name" required autoFocus maxLength={120}
          placeholder="Priya Sharma" onChange={(e) => setName(e.target.value)} />
        <label htmlFor="email">Work email</label>
        <input id="email" type="email" value={email} autoComplete="email" required
          placeholder="you@company.com" onChange={(e) => setEmail(e.target.value)} />
        <label htmlFor="team">Team</label>
        <select id="team" value={costCenter} onChange={(e) => setCostCenter(e.target.value)}>
          <option value="ENG">Engineering (ENG)</option>
          <option value="OPS">Operations (OPS)</option>
        </select>
        <label htmlFor="password">Password</label>
        <PasswordInput id="password" value={password} onChange={setPassword} autoComplete="new-password" />
        {password && (
          <div className={`meter s${s.score}`}>
            <div className="meter-bars">{[0, 1, 2, 3].map((i) => <span key={i} className={i < s.score ? 'on' : ''} />)}</div>
            <span>{s.label}</span>
          </div>
        )}
        <label className="check">
          <input type="checkbox" checked={agree} onChange={(e) => setAgree(e.target.checked)} required />
          I agree to follow my company's purchasing policy.
        </label>
        <button className="primary lg block" disabled={busy || !agree}>
          {busy ? <><span className="spinner" /> Creating account…</> : 'Create account'}
        </button>
      </form>
      <p className="auth-switch">Already have an account? <Link to="/signin">Sign in</Link></p>
    </Shell>
  )
}
