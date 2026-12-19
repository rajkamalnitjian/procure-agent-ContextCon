import type { ReactNode } from 'react'
import { Icon, type IconName } from './Icon'

export function PageHead({ title, subtitle, children }: { title: string; subtitle?: ReactNode; children?: ReactNode }) {
  return (
    <div className="page-head">
      <div>
        <h1>{title}</h1>
        {subtitle && <p className="muted">{subtitle}</p>}
      </div>
      {children}
    </div>
  )
}

export function Stat({ icon, label, value, tone = 'accent' }: {
  icon: IconName; label: string; value: ReactNode; tone?: 'accent' | 'good' | 'warn' | 'bad' | 'info'
}) {
  return (
    <div className="stat">
      <div className={`ico tone-${tone}`}><Icon name={icon} /></div>
      <div>
        <div className="val">{value}</div>
        <div className="lbl">{label}</div>
      </div>
    </div>
  )
}

export function Empty({ icon, children }: { icon: IconName; children: ReactNode }) {
  return (
    <div className="empty">
      <Icon name={icon} size={40} />
      <div>{children}</div>
    </div>
  )
}

const AVATAR_COLORS = ['#6366f1', '#0ea5e9', '#10b981', '#f59e0b', '#ec4899', '#8b5cf6', '#14b8a6', '#f97316', '#64748b']

export function Avatar({ name, id }: { name: string; id: number }) {
  const initials = name.replace(/\(.*\)/, '').trim().split(/\s+/).map((p) => p[0]).slice(0, 2).join('')
  return <div className="avatar" style={{ background: AVATAR_COLORS[id % AVATAR_COLORS.length] }}>{initials}</div>
}
