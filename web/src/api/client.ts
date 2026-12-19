import type {
  AppUser, ApprovalTask, Budget, DecisionEvent, EscalationTicket, OrderView, PolicyRule,
  NegotiationView, PurchaseOrder, PurchaseRequest, Quote, RequestMessage, Supplier, SupplierReplyResult,
} from './types'

const BASE = '/api/v1'

/** The demo sign-in: the user picked in the switcher, sent with every API call. */
export function currentUserId(): string {
  return localStorage.getItem('userId') ?? '2'
}

async function http<T>(path: string, init?: RequestInit): Promise<T> {
  // Spread init first, then headers: a `headers: undefined` in init must not wipe out Content-Type,
  // or Spring rejects every JSON body with 415.
  const res = await fetch(BASE + path, {
    ...init,
    headers: { 'Content-Type': 'application/json', 'X-User-Id': currentUserId(), ...(init?.headers ?? {}) },
  })
  if (!res.ok) {
    const body = await res.json().catch(() => ({}))
    throw new Error(body.error ?? `${res.status} ${res.statusText}`)
  }
  return res.json() as Promise<T>
}

const post = <T>(path: string, body?: unknown, headers?: Record<string, string>) =>
  http<T>(path, { method: 'POST', body: body === undefined ? undefined : JSON.stringify(body), headers })

export const api = {
  users: () => http<AppUser[]>('/users'),
  suppliers: () => http<Supplier[]>('/suppliers'),

  requests: () => http<PurchaseRequest[]>('/requests'),
  request: (id: number) => http<PurchaseRequest>(`/requests/${id}`),
  createRequest: (requesterId: number, costCenter: string, text: string) =>
    post<PurchaseRequest>('/requests', { requesterId, costCenter, text }),
  messages: (id: number) => http<RequestMessage[]>(`/requests/${id}/messages`),
  reply: (id: number, text: string) => post<RequestMessage>(`/requests/${id}/messages`, { text }),
  runAgent: (id: number) => post<{ started: boolean }>(`/requests/${id}/run`),
  events: (id: number) => http<DecisionEvent[]>(`/requests/${id}/events`),
  quotes: (id: number) => http<Quote[]>(`/requests/${id}/quotes`),

  negotiations: (supplierId?: number, status?: string) => {
    const q = new URLSearchParams()
    if (supplierId) q.set('supplierId', String(supplierId))
    if (status) q.set('status', status)
    const qs = q.toString()
    return http<NegotiationView[]>(`/negotiations${qs ? `?${qs}` : ''}`)
  },
  supplierReply: (id: number, decision: 'ACCEPT' | 'COUNTER' | 'REJECT', counterInr: number | null, message: string) =>
    post<SupplierReplyResult>(`/negotiations/${id}/supplier-reply`, { decision, counterInr, message }),

  approvals: (status?: string) => http<ApprovalTask[]>(`/approvals${status ? `?status=${status}` : ''}`),
  decide: (id: number, approverId: number, decision: 'APPROVE' | 'REJECT', comment: string) =>
    post<ApprovalTask>(`/approvals/${id}/decision`, { approverId, decision, comment }),

  orders: () => http<PurchaseOrder[]>('/orders'),
  order: (id: number) => http<OrderView>(`/orders/${id}`),

  escalations: () => http<EscalationTicket[]>('/escalations'),
  resolveEscalation: (id: number, note: string) => post<EscalationTicket>(`/escalations/${id}/resolve`, { note }),

  rules: () => http<PolicyRule[]>('/policy/rules'),
  budgets: () => http<Budget[]>('/budgets'),
}

/** Opens the live decision stream for a request. Returns a function that closes it. */
export function streamEvents(requestId: number, onEvent: (e: DecisionEvent) => void): () => void {
  const source = new EventSource(`${BASE}/requests/${requestId}/stream?userId=${currentUserId()}`)
  source.addEventListener('decision', (msg) => onEvent(JSON.parse((msg as MessageEvent).data)))
  return () => source.close()
}
