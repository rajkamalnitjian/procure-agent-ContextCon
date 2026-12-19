/** Formats paise as rupees with Indian digit grouping, e.g. 150000000 -> "₹15,00,000". */
export function inr(paise: number | null | undefined): string {
  if (paise == null) return '—'
  return '₹' + Math.round(paise / 100).toLocaleString('en-IN')
}

export function time(iso: string | null | undefined): string {
  if (!iso) return ''
  return new Date(iso).toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', second: '2-digit' })
}

export function label(status: string): string {
  return status.toLowerCase().replaceAll('_', ' ')
}

/** Short date and time, e.g. "19 Dec, 13:05". */
export function when(iso: string | null | undefined): string {
  if (!iso) return ''
  return new Date(iso).toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })
}
