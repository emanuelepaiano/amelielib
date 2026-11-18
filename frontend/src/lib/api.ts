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
 * Fetch interno: sessione FE9 + gestione 401.
 * - Per i body `FormData` NON imposta `Content-Type` (il browser genera il
 *   boundary multipart); per gli altri body usa `application/json`.
 */
async function request(path: string, init?: RequestInit): Promise<Response> {
  const session = getSession()
  try {
    return await fetch(path, {
      ...init,
      headers: {
        ...(init?.body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
        ...(session ? { Authorization: `Bearer ${session.token}` } : {}),
        ...(init?.headers ?? {})
      }
    })
  } catch {
    throw new ApiError(0, translate(getStoredLang(), 'api.unreachable'))
  }
}

/** Corpo JSON d'errore `{message}` oppure null (nessun corpo JSON). */
async function errorMessage(res: Response): Promise<string | undefined> {
  try {
    return ((await res.json()) as { message?: string }).message
  } catch {
    return undefined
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
  const res = await request(path, init)
  if (res.status === 204) return undefined as T

  const message = await errorMessage(res)
  if (!res.ok) {
    if (res.status === 401) onUnauthorized(path)
    throw new ApiError(res.status, message ?? translate(getStoredLang(), 'api.errorStatus', { status: res.status }))
  }
  try {
    return (await res.json()) as T
  } catch {
    return null as T
  }
}

/**
 * AM10 (TAM10.2): GET che restituisce il corpo come testo (export CSV,
 * `Content-Type: text/csv`). Stesse regole di `api()` (auth, 401, ApiError).
 */
export async function apiText(path: string): Promise<string> {
  const res = await request(path)
  const message = await errorMessage(res)
  if (!res.ok) {
    if (res.status === 401) onUnauthorized(path)
    throw new ApiError(res.status, message ?? translate(getStoredLang(), 'api.errorStatus', { status: res.status }))
  }
  return res.text()
}
