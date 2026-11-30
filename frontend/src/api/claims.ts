import { api } from './http'

export type ClaimType = 'AUTO' | 'PROPERTY' | 'TRAVEL' | 'HEALTH'
export type ClaimStatus = 'SUBMITTED' | 'IN_REVIEW' | 'APPROVED' | 'REJECTED'

export const CLAIM_TYPES: Record<ClaimType, string> = {
  AUTO: 'Auto',
  PROPERTY: 'Property',
  TRAVEL: 'Travel',
  HEALTH: 'Health',
}

export const CLAIM_STATUSES: Record<ClaimStatus, string> = {
  SUBMITTED: 'Submitted',
  IN_REVIEW: 'In review',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
}

export interface Claim {
  id: string
  reference: string
  type: ClaimType
  status: ClaimStatus
  incidentDate: string
  description: string
  amountClaimed: number
  customer: { id: string; fullName: string; email: string }
  createdAt: string
  updatedAt: string
}

export interface ClaimEvent {
  id: string
  fromStatus: ClaimStatus | null
  toStatus: ClaimStatus
  note: string | null
  actor: { fullName: string; role: 'CUSTOMER' | 'ADJUSTER' }
  at: string
}

/** A claim with its history and the statuses the viewer may move it to (empty for customers). */
export interface ClaimDetail extends Claim {
  history: ClaimEvent[]
  nextStatuses: ClaimStatus[]
}

export interface Page<T> {
  items: T[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export interface ClaimFilters {
  status?: ClaimStatus
  type?: ClaimType
  search?: string
  page?: number
}

export interface NewClaim {
  type: ClaimType | ''
  incidentDate: string
  amountClaimed: string
  description: string
}

/** Query string for the claim list, leaving out filters that aren't set. */
export function claimQuery(filters: ClaimFilters, size = 20): string {
  const params = new URLSearchParams()
  if (filters.status) params.set('status', filters.status)
  if (filters.type) params.set('type', filters.type)
  if (filters.search?.trim()) params.set('search', filters.search.trim())
  if (filters.page) params.set('page', String(filters.page))
  params.set('size', String(size))
  return params.toString()
}

export const listClaims = (token: string | null, filters: ClaimFilters = {}, size = 20) =>
  api<Page<Claim>>(`/claims?${claimQuery(filters, size)}`, { token })

export const getClaim = (token: string | null, id: string) =>
  api<ClaimDetail>(`/claims/${encodeURIComponent(id)}`, { token })

export const moveClaim = (token: string | null, id: string, status: ClaimStatus, note: string) =>
  api<ClaimDetail>(`/claims/${encodeURIComponent(id)}/transitions`, {
    method: 'POST',
    token,
    body: { status, note: note.trim() || null },
  })

export const createClaim = (token: string | null, claim: NewClaim) =>
  api<Claim>('/claims', {
    method: 'POST',
    token,
    // Send exactly what was typed; the server validates and explains any problem
    body: {
      type: claim.type || null,
      incidentDate: claim.incidentDate || null,
      amountClaimed: claim.amountClaimed === '' ? null : Number(claim.amountClaimed),
      description: claim.description,
    },
  })
