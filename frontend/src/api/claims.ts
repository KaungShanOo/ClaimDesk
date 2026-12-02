import { todayIso } from '@/utils/format'
import { api, ApiError, download } from './http'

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
  /** The adjuster reviewing the claim, or who decided it; null until review starts */
  reviewer: { id: string; fullName: string } | null
  createdAt: string
  updatedAt: string
}

/**
 * What a history entry records. Only STATUS_CHANGED changes the status; the others keep it, so fromStatus and
 * toStatus are both the status at the time. Customers never see TAKEN_OVER.
 */
export type ClaimEventKind =
  'STATUS_CHANGED' | 'TAKEN_OVER' | 'EDITED' | 'DOCUMENT_ADDED' | 'DOCUMENT_REMOVED'

export interface ClaimEvent {
  id: string
  kind: ClaimEventKind
  fromStatus: ClaimStatus | null
  toStatus: ClaimStatus
  /**
   * A status change's reason, what an edit changed (one change per line), or the file name of a document added
   * or removed
   */
  note: string | null
  actor: { fullName: string; role: 'CUSTOMER' | 'ADJUSTER' }
  at: string
}

export interface Attachment {
  id: string
  fileName: string
  contentType: string
  sizeBytes: number
  uploadedBy: string
  uploadedAt: string
  /**
   * A signed link to a small JPEG preview, for photos where the thumbnail Lambda runs; null otherwise. The preview
   * is made in the background after upload, so the link can fail at first: show a plain icon then.
   */
  thumbnailUrl: string | null
}

/**
 * A claim with its history and what the viewer may do with it: the statuses they may move it to (empty for
 * customers, and for adjusters other than the reviewer once review starts), whether they may take the review over
 * from another adjuster, and whether they may edit or delete it and remove its documents (its customer, before
 * review starts).
 */
export interface ClaimDetail extends Claim {
  history: ClaimEvent[]
  documents: Attachment[]
  nextStatuses: ClaimStatus[]
  canTakeOver: boolean
  editable: boolean
}

export interface Page<T> {
  items: T[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

/** The columns the claim list can be sorted by. SUBMITTED (newest first) is the server's default. */
export type ClaimSortKey =
  | 'SUBMITTED'
  | 'REFERENCE'
  | 'CUSTOMER'
  | 'TYPE'
  | 'INCIDENT_DATE'
  | 'AMOUNT'
  | 'STATUS'
  | 'REVIEWER'
export type SortDirection = 'ASC' | 'DESC'

export interface ClaimSorting {
  by: ClaimSortKey
  direction: SortDirection
}

export interface ClaimFilters {
  status?: ClaimStatus
  type?: ClaimType
  search?: string
  /** Adjusters: only claims they're reviewing or have decided */
  mine?: boolean
  /** Unset means newest first */
  sort?: ClaimSorting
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
  if (filters.mine) params.set('mine', 'true')
  if (filters.sort) {
    params.set('sort', filters.sort.by)
    params.set('direction', filters.sort.direction)
  }
  if (filters.page) params.set('page', String(filters.page))
  params.set('size', String(size))
  return params.toString()
}

export const listClaims = (filters: ClaimFilters = {}, size = 20) =>
  api<Page<Claim>>(`/claims?${claimQuery(filters, size)}`)

/**
 * The most claims one CSV export holds. Must match ClaimService.MAX_EXPORT_ROWS on the backend, which enforces it;
 * here it only decides when to warn that an export is cut off.
 */
export const MAX_EXPORT_ROWS = 5000

/** The claims these filters show as CSV, in the same order and across every page (adjusters only). */
export function claimExportPath(filters: ClaimFilters): string {
  const params = new URLSearchParams(claimQuery(filters))
  params.delete('page')
  params.delete('size')
  const query = params.toString()
  return query ? `/claims/export?${query}` : '/claims/export'
}

/**
 * Downloads the claims these filters show as a CSV file; throws ApiError if the server refuses. Named with the
 * adjuster's own date: the server only knows UTC, which is a day off for part of the day outside it.
 */
export const exportClaims = (filters: ClaimFilters) =>
  download(claimExportPath(filters), `claims-${todayIso()}.csv`)

/** The adjuster queue at a glance (adjusters only). */
export interface QueueSummary {
  submitted: number
  inReview: number
  /** New claims nobody has started reviewing for more than `waitingAlertDays` days */
  waitingTooLong: number
  waitingAlertDays: number
}

export const getQueueSummary = () => api<QueueSummary>('/claims/summary')

export const getClaim = (id: string) => api<ClaimDetail>(`/claims/${encodeURIComponent(id)}`)

export const moveClaim = (id: string, status: ClaimStatus, note: string) =>
  api<ClaimDetail>(`/claims/${encodeURIComponent(id)}/transitions`, {
    method: 'POST',
    body: { status, note: note.trim() || null },
  })

/** Makes the signed-in adjuster the reviewer of a claim another adjuster is reviewing. */
export const takeOverClaim = (id: string) =>
  api<ClaimDetail>(`/claims/${encodeURIComponent(id)}/take-over`, { method: 'POST' })

// Send exactly what was typed; the server validates and explains any problem
const claimBody = (claim: NewClaim) => ({
  type: claim.type || null,
  incidentDate: claim.incidentDate || null,
  amountClaimed: claim.amountClaimed === '' ? null : Number(claim.amountClaimed),
  description: claim.description,
})

export const createClaim = (claim: NewClaim) =>
  api<Claim>('/claims', { method: 'POST', body: claimBody(claim) })

/** The customer corrects their claim; only before review starts. */
export const updateClaim = (id: string, claim: NewClaim) =>
  api<ClaimDetail>(`/claims/${encodeURIComponent(id)}`, { method: 'PUT', body: claimBody(claim) })

/** The customer deletes their claim, its history and documents; only before review starts. */
export const deleteClaim = (id: string) =>
  api<void>(`/claims/${encodeURIComponent(id)}`, { method: 'DELETE' })

/** The claim's details as the form edits them. */
export const claimForm = (claim: Claim): NewClaim => ({
  type: claim.type,
  incidentDate: claim.incidentDate,
  amountClaimed: String(claim.amountClaimed),
  description: claim.description,
})

export const ALLOWED_FILE_TYPES: Record<string, string> = {
  'application/pdf': 'PDF',
  'image/png': 'PNG',
  'image/jpeg': 'JPEG',
}
export const MAX_FILE_BYTES = 10 * 1024 * 1024

interface UploadTicket {
  attachmentId: string
  url: string
  headers: Record<string, string>
}

/**
 * Uploads one file: asks the API for a signed link, PUTs the file straight to storage, then asks the API
 * to verify it. Throws ApiError with the server's message if any step is refused.
 */
export async function uploadDocument(claimId: string, file: File): Promise<Attachment> {
  const base = `/claims/${encodeURIComponent(claimId)}/attachments`
  const ticket = await api<UploadTicket>(base, {
    method: 'POST',
    body: { fileName: file.name, contentType: file.type, sizeBytes: file.size },
  })
  let res: Response
  try {
    res = await fetch(ticket.url, { method: 'PUT', headers: ticket.headers, body: file })
  } catch {
    throw new ApiError(0, "The upload didn't go through. Check your connection and try again.")
  }
  if (!res.ok) throw new ApiError(res.status, 'Storage refused the upload. Please try again.')
  return api<Attachment>(`${base}/${ticket.attachmentId}/complete`, { method: 'POST' })
}

/** The customer removes a document; only before review starts. */
export const deleteDocument = (claimId: string, attachmentId: string) =>
  api<void>(
    `/claims/${encodeURIComponent(claimId)}/attachments/${encodeURIComponent(attachmentId)}`,
    { method: 'DELETE' },
  )

export const getDownloadLink = (claimId: string, attachmentId: string) =>
  api<{ url: string }>(
    `/claims/${encodeURIComponent(claimId)}/attachments/${encodeURIComponent(attachmentId)}/download`,
  )
