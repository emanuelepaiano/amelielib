import { clearSession, getSession } from './auth'
import { getStoredLang, translate } from '../i18n'

/**
 * Errore API: `status` è il codice HTTP (0 = server irraggiungibile).
 * `message` proviene dal body JSON `{timestamp, status, error, message}`
 * dell'API (GlobalExceptionHandler) ed è già in italiano.
 */
export class ApiError extends Error {
  constructor(public readonly status: number, message: string) {
    super(message)
    this.name = 'ApiError'
  }
}

/**
 * FE9: se la sessione è scaduta/invalida l'API risponde 401 → rimuoviamo la
 * sessione e riportiamo alla schermata di login (se non ci siamo già).
 */
function onUnauthorized(path: string): void {
  if (path.startsWith('/api/auth/')) return // il login non genera redirect
  clearSession()
  if (typeof window !== 'undefined' && window.location.hash !== '#/login') {
    window.location.hash = '/login'
  }
}

/**
 * Wrapper fetch tipizzato per l'API.
 * - JSON in/out; 204 → undefined.
 * - FE9: invia `Authorization: Bearer <token>` se c'è una sessione attiva;
 *   401 → sessione rimossa e redirect a `#/login`.
 * - Non 2xx → lancia ApiError con il `message` del body (o fallback).
 */
export async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const session = getSession()
  let res: Response
  try {
    res = await fetch(path, {
      ...init,
      headers: {
        'Content-Type': 'application/json',
        ...(session ? { Authorization: `Bearer ${session.token}` } : {}),
        ...(init?.headers ?? {})
      }
    })
  } catch {
    throw new ApiError(0, translate(getStoredLang(), 'api.unreachable'))
  }

  if (res.status === 204) return undefined as T

  let data: { message?: string } | null = null
  try {
    data = (await res.json()) as { message?: string }
  } catch {
    // nessun corpo JSON: usiamo il fallback
  }

  if (!res.ok) {
    if (res.status === 401) onUnauthorized(path)
    throw new ApiError(res.status, data?.message ?? translate(getStoredLang(), 'api.errorStatus', { status: res.status }))
  }
  return data as T
}
