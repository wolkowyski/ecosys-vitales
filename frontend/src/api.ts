/** Minimal API client: JSON requests with the session token and readable errors. */
const TOKEN_KEY = 'vitales.token'

export const tokenStore = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (token: string) => localStorage.setItem(TOKEN_KEY, token),
  clear: () => localStorage.removeItem(TOKEN_KEY),
}

export class ApiError extends Error {
  status: number
  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

type Params = Record<string, string | number | boolean | null | undefined>

function url(path: string, params?: Params) {
  const query = new URLSearchParams()
  Object.entries(params ?? {}).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') query.set(k, String(v))
  })
  const qs = query.toString()
  return `/api${path}${qs ? `?${qs}` : ''}`
}

/** The answer, or an ApiError with the message of the API. A 401 outside the login means the session ended. */
async function send(method: string, path: string, options: { params?: Params; body?: unknown } = {}): Promise<Response> {
  const headers: Record<string, string> = {}
  const token = tokenStore.get()
  if (token) headers.Authorization = `Bearer ${token}`
  if (options.body !== undefined) headers['Content-Type'] = 'application/json'
  const response = await fetch(url(path, options.params), {
    method, headers, body: options.body === undefined ? undefined : JSON.stringify(options.body),
  }).catch(() => { throw new ApiError(0, 'No hay conexión con el sistema. Probá de nuevo en un momento.') })
  if (response.ok) return response
  if (response.status === 401 && !path.startsWith('/auth/login')) {
    window.dispatchEvent(new Event('vitales:expired'))
    throw new ApiError(401, 'Tu sesión terminó')
  }
  const { detail } = await response.json().catch(() => ({})) as { detail?: string }
  throw new ApiError(response.status, detail || `Error ${response.status}`)
}

async function request<T>(...args: Parameters<typeof send>): Promise<T> {
  const text = await (await send(...args)).text()
  return (text ? JSON.parse(text) : undefined) as T
}

export interface LoginResult {
  accessToken: string | null
  mfaRequired: boolean
  mfaToken: string | null
}

export const api = {
  get: <T>(path: string, params?: Params) => request<T>('GET', path, { params }),
  post: <T>(path: string, body?: unknown) => request<T>('POST', path, { body }),
  put: <T>(path: string, body?: unknown) => request<T>('PUT', path, { body }),
  patch: <T>(path: string, body?: unknown) => request<T>('PATCH', path, { body }),
  delete: <T>(path: string) => request<T>('DELETE', path),

  /** Downloads a CSV that needs the session token. */
  async download(path: string) {
    const response = await send('GET', path)
    const href = URL.createObjectURL(await response.blob())
    const name = /filename="([^"]+)"/.exec(response.headers.get('Content-Disposition') ?? '')?.[1] ?? 'informe.csv'
    const a = document.createElement('a')
    a.href = href
    a.download = name
    a.click()
    setTimeout(() => URL.revokeObjectURL(href), 60_000)
  },
}
