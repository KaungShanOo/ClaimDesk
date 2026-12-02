// Thin wrapper around fetch for the ClaimDesk API: JSON in and out, readable errors. The login is an HttpOnly cookie
// the browser sends by itself (this code never sees the token).

/** Error body the backend sends (RFC 9457 problem detail), with per-field messages on validation errors. */
interface Problem {
  detail?: string
  errors?: Record<string, string>
}

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly fieldErrors: Record<string, string> = {},
  ) {
    super(message)
  }
}

interface RequestOptions {
  method?: string
  body?: unknown
}

export async function api<T>(
  path: string,
  { method = 'GET', body }: RequestOptions = {},
): Promise<T> {
  // The API only accepts the login cookie on changes when this header is present, which other sites can't add (CSRF)
  const headers: Record<string, string> = { 'X-Requested-With': 'XMLHttpRequest' }
  if (body !== undefined) headers['Content-Type'] = 'application/json'

  let res: Response
  try {
    res = await fetch(`/api${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, "Can't reach the server. Check your connection and try again.")
  }

  if (!res.ok) throw await errorFrom(res)
  return res.status === 204 ? (undefined as T) : ((await res.json()) as T)
}

async function errorFrom(res: Response): Promise<ApiError> {
  const problem: Problem = await res.json().catch(() => ({}))
  return new ApiError(
    res.status,
    problem.detail ?? 'Something went wrong. Please try again.',
    problem.errors,
  )
}

const REVOKE_DOWNLOAD_AFTER_MS = 60_000

/**
 * Downloads a file from the API and saves it as `name`, or else under the name the server gives. Fetched rather than
 * linked, so a refusal (an expired login, the rate limit) throws a readable ApiError instead of being saved as the
 * file.
 */
export async function download(path: string, name?: string): Promise<void> {
  let res: Response
  try {
    res = await fetch(`/api${path}`, { headers: { 'X-Requested-With': 'XMLHttpRequest' } })
  } catch {
    throw new ApiError(0, "Can't reach the server. Check your connection and try again.")
  }
  if (!res.ok) throw await errorFrom(res)

  const url = URL.createObjectURL(await res.blob())
  const link = document.createElement('a')
  link.href = url
  link.download = name ?? fileName(res.headers.get('Content-Disposition')) ?? 'download'
  document.body.append(link)
  link.click()
  link.remove()
  // The click only queues the download, and some browsers (Firefox, Safari) read the file later: freeing it at once
  // can fail the download. A minute is ample; until then the file just stays in memory.
  setTimeout(() => URL.revokeObjectURL(url), REVOKE_DOWNLOAD_AFTER_MS)
}

/**
 * The file name in a Content-Disposition header such as `attachment; filename="claims-2026-12-02.csv"`. A name in
 * the `filename*=UTF-8''…` form (RFC 6266), which servers add for names outside ASCII, wins over the plain one.
 */
export function fileName(contentDisposition: string | null): string | undefined {
  if (!contentDisposition) return undefined
  const encoded = contentDisposition.match(/(?:^|;)\s*filename\*\s*=\s*[^']*'[^']*'([^;]+)/i)?.[1]
  if (encoded) {
    try {
      return decodeURIComponent(encoded.trim())
    } catch {
      // Badly encoded: fall back to the plain name
    }
  }
  const plain = contentDisposition.match(/(?:^|;)\s*filename\s*=\s*(?:"([^"]*)"|([^;]+))/i)
  return (plain?.[1] ?? plain?.[2]?.trim()) || undefined
}
