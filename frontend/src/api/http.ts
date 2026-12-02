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

  if (!res.ok) {
    const problem: Problem = await res.json().catch(() => ({}))
    throw new ApiError(
      res.status,
      problem.detail ?? 'Something went wrong. Please try again.',
      problem.errors,
    )
  }
  return res.status === 204 ? (undefined as T) : ((await res.json()) as T)
}
