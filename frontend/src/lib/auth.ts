/**
 * FE9: sessione di autenticazione persistita in `localStorage`
 * (sopravvive al refresh della SPA; il token resta valido lato API per 12 ore).
 */
export interface Session {
  token: string
  username: string
  role: string
}

const KEY = 'lib.auth.session'

export function getSession(): Session | null {
  try {
    const raw = localStorage.getItem(KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as Partial<Session> | null
    if (!parsed || typeof parsed.token !== 'string' || parsed.token.length === 0) return null
    return {
      token: parsed.token,
      username: typeof parsed.username === 'string' ? parsed.username : '',
      role: typeof parsed.role === 'string' ? parsed.role : ''
    }
  } catch {
    return null
  }
}

export function setSession(session: Session): void {
  localStorage.setItem(KEY, JSON.stringify(session))
}

export function clearSession(): void {
  localStorage.removeItem(KEY)
}
