/** RFC 7807 ProblemDetail error payload returned by the Spring Boot API. */
export interface ProblemDetailPayload {
  type?: string
  title?: string
  status?: number
  detail?: string
  code?: string
  errors?: Record<string, string>
}

export class ApiError extends Error {
  readonly status: number
  readonly title: string
  readonly code: string
  readonly fieldErrors: Record<string, string>
  readonly type?: string

  constructor(params: {
    status: number
    message: string
    title?: string
    code?: string
    fieldErrors?: Record<string, string>
    type?: string
  }) {
    super(params.message)
    this.name = 'ApiError'
    this.status = params.status
    this.title = params.title ?? 'Request Failed'
    this.code = params.code ?? 'request-failed'
    this.fieldErrors = params.fieldErrors ?? {}
    this.type = params.type
  }
}

export function parseProblemDetail(status: number, body: unknown, fallbackMessage?: string): ApiError {
  if (body && typeof body === 'object') {
    const rec = body as ProblemDetailPayload
    const message =
      typeof rec.detail === 'string' && rec.detail.trim()
        ? rec.detail
        : typeof rec.title === 'string' && rec.title.trim()
          ? rec.title
          : (fallbackMessage ?? `Request failed with status ${status}`)

    const fieldErrors: Record<string, string> = {}
    if (rec.errors && typeof rec.errors === 'object') {
      for (const [key, val] of Object.entries(rec.errors)) {
        if (typeof val === 'string') {
          fieldErrors[key] = val
        }
      }
    }

    return new ApiError({
      status: typeof rec.status === 'number' ? rec.status : status,
      title: typeof rec.title === 'string' ? rec.title : undefined,
      message,
      code: typeof rec.code === 'string' ? rec.code : undefined,
      fieldErrors,
      type: typeof rec.type === 'string' ? rec.type : undefined,
    })
  }

  return new ApiError({
    status,
    message: fallbackMessage ?? `Request failed with status ${status}`,
  })
}

export interface ApiRequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  body?: unknown
  query?: Record<string, string | number | boolean | null | undefined>
  signal?: AbortSignal
  baseUrl?: string
}

export function buildQueryString(
  query?: Record<string, string | number | boolean | null | undefined>,
): string {
  if (!query) return ''
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== null && value !== '') {
      params.set(key, String(value))
    }
  }
  const encoded = params.toString()
  return encoded ? `?${encoded}` : ''
}

export async function apiRequest<T>(path: string, options: ApiRequestOptions = {}): Promise<T> {
  const { method = 'GET', body, query, signal, baseUrl = '' } = options
  const url = `${baseUrl}${path}${buildQueryString(query)}`

  const headers: Record<string, string> = {
    Accept: 'application/json',
  }
  let serializedBody: string | undefined
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
    serializedBody = JSON.stringify(body)
  }

  const response = await fetch(url, {
    method,
    headers,
    body: serializedBody,
    signal,
  })

  if (!response.ok) {
    let parsed: unknown
    const contentType = response.headers.get('content-type') ?? ''
    if (contentType.includes('json')) {
      try {
        parsed = await response.json()
      } catch {
        parsed = undefined
      }
    }
    throw parseProblemDetail(response.status, parsed, response.statusText || undefined)
  }

  if (response.status === 204) {
    return undefined as T
  }

  const text = await response.text()
  if (!text) {
    return undefined as T
  }
  return JSON.parse(text) as T
}
