// Thin wrapper around fetch for the ClaimDesk API: JSON in and out, bearer token, readable errors.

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
  token?: string | null
}

export async function api<T>(
  path: string,
  { method = 'GET', body, token }: RequestOptions = {},
): Promise<T> {
  const headers: Record<string, string> = {}
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (token) headers.Authorization = `Bearer ${token}`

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
