export type Role = 'REQUESTER' | 'MANAGER' | 'FINANCE'

export interface AppUser {
  id: number
  name: string
  email: string
  role: Role
  managerId: number | null
  costCenter: string
}

export type RequestStatus =
  | 'SUBMITTED' | 'CLARIFYING' | 'SOURCING' | 'NEGOTIATING' | 'POLICY_CHECK'
  | 'AWAITING_APPROVAL' | 'PAYING' | 'ORDER_PLACED' | 'DELIVERED' | 'ESCALATED' | 'CANCELLED'

export interface PurchaseRequest {
  id: number
  requesterId: number
  rawText: string
  parsedSpec: string | null
  budgetPaise: number | null
  neededBy: string | null
  costCenter: string
  status: RequestStatus
  createdAt: string
}

export interface RequestMessage {
  id: number
  sender: 'AGENT' | 'USER'
  body: string
  createdAt: string
}

export interface DecisionEvent {
  id: number
  requestId: number
  actor: 'AGENT' | 'POLICY' | 'USER' | 'SYSTEM'
  type: string
  summary: string
  reason: string | null
  payload: string | null
  createdAt: string | null
}

export interface Quote {
  id: number
  supplierId: number
  productId: number
  qty: number
  totalPaise: number
  leadDays: number
  warrantyMonths: number
  score: number
  scoreBreakdown: string
  winner: boolean
  reason: string
}

export interface Supplier {
  id: number
  name: string
  rating: number
  avgLeadDays: number
  approved: boolean
  kycDone: boolean
  personality: string
  paymentTerms: string
}

export interface ApprovalTask {
  id: number
  orderId: number
  approverId: number
  status: 'PENDING' | 'APPROVED' | 'REJECTED'
  comment: string | null
  createdAt: string
}

export interface PurchaseOrder {
  id: number
  requestId: number
  supplierId: number
  totalPaise: number
  status: string
  poNumber: string | null
  createdAt: string
}

export interface ShipmentEvent {
  id: number
  status: string
  location: string
  occurredAt: string
}

export interface OrderView {
  order: PurchaseOrder
  lines: { id: number; productId: number; qty: number; unitPricePaise: number }[]
  shipments: ShipmentEvent[]
}

export interface EscalationTicket {
  id: number
  requestId: number
  reasonCode: string
  brief: string
  suggestedAction: string
  status: 'OPEN' | 'RESOLVED'
  createdAt: string
}

export interface PolicyRule {
  id: number
  code: string
  description: string
  ruleType: string
  params: string
  outcomeOnFail: 'NEEDS_APPROVAL' | 'BLOCK'
}

export interface Budget {
  id: number
  costCenter: string
  period: string
  limitPaise: number
  spentPaise: number
  reservedPaise: number
}
