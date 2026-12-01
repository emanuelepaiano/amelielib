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
export function onUnauthorized(path: string): void {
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

/** `message` dal body JSON d'errore, oppure undefined se assente/non JSON. */
function messageFromBody(body: unknown): string | undefined {
  if (body && typeof body === 'object' && typeof (body as { message?: unknown }).message === 'string') {
    return (body as { message: string }).message
  }
  return undefined
}

/**
 * Wrapper fetch tipizzato per l'API.
 * - JSON in/out; 204 → undefined.
 * - FE9: invia `Authorization: Bearer <token>` se c'è una sessione attiva;
 *   401 → sessione rimossa e redirect a `#/login`.
 * - Non 2xx → lancia ApiError con il `message` del body (o fallback).
 * - B-31: legge il corpo della risposta UNA sola volta — il secondo read dello
 *   stesso `Response` getta un TypeError nel browser, e il vecchio codice
 *   consumava il corpo con un `json()` preliminare per estrarre il messaggio
 *   d'errore (tutte le chiamate 2xx restituivano `null`).
 */
export async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await request(path, init)
  if (res.status === 204) return undefined as T

  let body: unknown
  try {
    body = await res.json()
  } catch {
    body = null
  }
  if (!res.ok) {
    if (res.status === 401) onUnauthorized(path)
    throw new ApiError(res.status, messageFromBody(body) ?? translate(getStoredLang(), 'api.errorStatus', { status: res.status }))
  }
  return body as T
}

/**
 * AM10 (TAM10.2): GET che restituisce il corpo come testo (export CSV,
 * `Content-Type: text/csv`). Stesse regole di `api()` (auth, 401, ApiError).
 * B-31: qui il corpo è letto una sola volta come testo — il vecchio codice
 * lo consumava con un `json()` preliminare e il successivo `text()` gettava.
 */
export async function apiText(path: string): Promise<string> {
  const res = await request(path)
  const text = await res.text()
  if (!res.ok) {
    if (res.status === 401) onUnauthorized(path)
    let message: string | undefined
    try {
      message = messageFromBody(JSON.parse(text))
    } catch {
      message = undefined
    }
    throw new ApiError(res.status, message ?? translate(getStoredLang(), 'api.errorStatus', { status: res.status }))
  }
  return text
}
