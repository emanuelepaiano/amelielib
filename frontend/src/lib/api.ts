/**
 * Errore API: `status` è il codice HTTP (0 = server irraggiungibile).
 * `message` proviene dal body JSON `{timestamp, status, error, message}`
 * dell'API v1.0.0 (GlobalExceptionHandler) ed è già in italiano.
 */
export class ApiError extends Error {
  constructor(public readonly status: number, message: string) {
    super(message)
    this.name = 'ApiError'
  }
}

/**
 * Wrapper fetch tipizzato per l'API v1.0.0.
 * - JSON in/out; 204 → undefined.
 * - Non 2xx → lancia ApiError con il `message` del body (o fallback).
 */
export async function api<T>(path: string, init?: RequestInit): Promise<T> {
  let res: Response
  try {
    res = await fetch(path, {
      ...init,
      headers: { 'Content-Type': 'application/json', ...(init?.headers ?? {}) }
    })
  } catch {
    throw new ApiError(0, 'Impossibile raggiungere il server. Il backend è attivo?')
  }

  if (res.status === 204) return undefined as T

  let data: { message?: string } | null = null
  try {
    data = (await res.json()) as { message?: string }
  } catch {
    // nessun corpo JSON: usiamo il fallback
  }

  if (!res.ok) {
    throw new ApiError(res.status, data?.message ?? `Errore ${res.status}`)
  }
  return data as T
}
