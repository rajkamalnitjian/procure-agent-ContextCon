export type Role = 'REQUESTER' | 'MANAGER' | 'FINANCE' | 'SUPPLIER'

export interface AppUser {
  id: number
  name: string
  email: string
  role: Role
  managerId: number | null
  costCenter: string
  supplierId: number | null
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
  actor: 'AGENT' | 'POLICY' | 'USER' | 'SYSTEM' | 'SUPPLIER'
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
  source?: 'CATALOG' | 'CRUSTDATA'
  domain?: string | null
  linkedinUrl?: string | null
  yearFounded?: number | null
  headcount?: number | null
  headquarters?: string | null
  verificationNote?: string | null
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
  updatedAt?: string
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
  resolution?: 'RESUME' | 'CANCEL' | 'CLOSE' | null
  resolutionNote?: string | null
  resolvedBy?: string | null
  resolvedAt?: string | null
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

export interface Negotiation {
  id: number
  requestId: number
  supplierId: number
  quoteId: number
  /** OPEN (supplier countered), AWAITING_SUPPLIER, AGREED or REJECTED */
  status: string
  startPaise: number
  finalPaise: number | null
}

export interface NegotiationRound {
  id: number
  createdAt: string
  roundNo: number
  sender: 'AGENT' | 'SUPPLIER'
  offerPaise: number
  terms: string
  message: string
}

export interface NegotiationView {
  negotiation: Negotiation
  supplierName: string
  supplierEmail: string
  item: string
  sku: string
  qty: number
  paymentTerms: string
  leadDays: number
  rounds: NegotiationRound[]
}

export interface SupplierReplyResult {
  negotiationId: number
  status: string
  supplierOfferPaise: number
  round: number
  finalOffer: boolean
  message: string
}
