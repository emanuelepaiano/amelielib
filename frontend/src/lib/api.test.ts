import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api, apiText, ApiError } from './api'

type FetchCall = { url: string; init?: RequestInit }

/** Stub di fetch che registra le chiamate e risponde secondo un handler. */
function mockFetch(handler: (url: string, init?: RequestInit) => { status: number; body?: unknown }): {
  calls: FetchCall[]
  fetchMock: ReturnType<typeof vi.fn>
} {
  const calls: FetchCall[] = []
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    calls.push({ url, init })
    const r = handler(url, init)
    const body = r.body === undefined ? undefined : r.body
    return {
      ok: r.status >= 200 && r.status < 300,
      status: r.status,
      json: async () => body
    } as unknown as Response
  })
  vi.stubGlobal('fetch', fetchMock)
  return { calls, fetchMock }
}

describe('api (wrapper fetch)', () => {
  it('PARSA il JSON 200', async () => {
    mockFetch(() => ({ status: 200, body: { id: 1, title: 'X' } }))
    const data = await api<{ id: number; title: string }>('/api/books/1')
    expect(data).toEqual({ id: 1, title: 'X' })
  })

  it('RESTITUISCE undefined per 204 (no body)', async () => {
    mockFetch(() => ({ status: 204 }))
    const data = await api<unknown>('/api/books/1', { method: 'DELETE' })
    expect(data).toBeUndefined()
  })

  it('LANCIA ApiError con il message del body per 400', async () => {
    mockFetch(() => ({ status: 400, body: { timestamp: 't', status: 400, error: 'Bad Request', message: 'Libro non disponibile' } }))
    await expect(api('/api/loans', { method: 'POST' })).rejects.toThrow(ApiError)
    try {
      await api('/api/loans', { method: 'POST' })
    } catch (e) {
      expect((e as ApiError).status).toBe(400)
      expect((e as ApiError).message).toBe('Libro non disponibile')
    }
  })

  it('LANCIA ApiError 404 con il message del body', async () => {
    mockFetch(() => ({ status: 404, body: { message: 'Libro non trovato con ID 99' } }))
    await expect(api('/api/books/99')).rejects.toThrow('Libro non trovato con ID 99')
  })

  it('LANCIA ApiError 0 se il server è irraggiungibile', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => {
        throw new TypeError('fetch failed')
      })
    )
    await expect(api('/api/books')).rejects.toThrow(ApiError)
    try {
      await api('/api/books')
    } catch (e) {
      expect((e as ApiError).status).toBe(0)
    }
  })

  it('INVIA il body JSON con Content-Type', async () => {
    const { calls } = mockFetch(() => ({ status: 201, body: { id: 1 } }))
    await api('/api/books', { method: 'POST', body: JSON.stringify({ title: 'A', author: 'B' }) })
    expect(calls[0].init?.method).toBe('POST')
    expect(JSON.stringify(calls[0].init?.headers)).toContain('application/json')
  })

  // ---- FE9: autenticazione ------------------------------------------------------

  beforeEach(() => {
    localStorage.clear()
  })

  it("INVIA Authorization: Bearer <token> se c'è una sessione", async () => {
    localStorage.setItem(
      'lib.auth.session',
      JSON.stringify({ token: 'tok-123', username: 'admin', role: 'ADMIN' })
    )
    const { calls } = mockFetch(() => ({ status: 200, body: { content: [] } }))
    await api('/api/books')
    expect(JSON.stringify(calls[0].init?.headers)).toContain('Bearer tok-123')
  })

  it('SU 401 rimuove la sessione e redirect a #/login', async () => {
    localStorage.setItem(
      'lib.auth.session',
      JSON.stringify({ token: 'tok-123', username: 'admin', role: 'ADMIN' })
    )
    window.location.hash = '/libri'
    mockFetch(() => ({ status: 401, body: { message: 'Non autenticato: token assente o non valido' } }))
    await expect(api('/api/books')).rejects.toThrow('Non autenticato: token assente o non valido')
    expect(localStorage.getItem('lib.auth.session')).toBeNull()
    expect(window.location.hash).toBe('#/login')
  })

  it('SU 401 da /api/auth/login NON fa redirect (si è già in login)', async () => {
    window.location.hash = '/login'
    mockFetch(() => ({ status: 401, body: { message: 'Credenziali non valide' } }))
    await expect(api('/api/auth/login', { method: 'POST', body: '{}' })).rejects.toThrow('Credenziali non valide')
    expect(window.location.hash).toBe('#/login')
  })
})

// ---- B-31: Response a lettura singola (semantica reale del browser) --------

/**
 * B-31: risposta il cui corpo si può leggere UNA sola volta, come un
 * `Response` reale del browser. Il finto object di `mockFetch` con `json()`
 * ri-chiamabile nascondeva il bug di doppia lettura del corpo.
 */
function singleReadResponse(status: number, body: unknown): Response {
  let consumed = false
  const consume = () => {
    if (consumed) throw new TypeError('Body has already been read')
    consumed = true
  }
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => {
      consume()
      return body
    },
    text: async () => {
      consume()
      return typeof body === 'string' ? body : JSON.stringify(body)
    }
  } as unknown as Response
}

describe('api — Response a lettura singola (B-31)', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('PARSA il JSON 200 da una Response a lettura singola (non restituisce null)', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => singleReadResponse(200, { token: 'tok-1', username: 'admin', role: 'ADMIN' })))
    const data = await api<{ token: string; username: string; role: string }>('/api/auth/login', { method: 'POST', body: '{}' })
    expect(data).toEqual({ token: 'tok-1', username: 'admin', role: 'ADMIN' })
  })

  it('LANCIA ApiError con il message del body per 400 da una Response a lettura singola', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => singleReadResponse(400, { message: 'Libro non disponibile' })))
    await expect(api('/api/loans', { method: 'POST', body: '{}' })).rejects.toThrow(ApiError)
    try {
      await api('/api/loans', { method: 'POST', body: '{}' })
    } catch (e) {
      expect((e as ApiError).status).toBe(400)
      expect((e as ApiError).message).toBe('Libro non disponibile')
    }
  })

  it('apiText RESTITUISCE il corpo testuale da una Response a lettura singola (export CSV)', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => singleReadResponse(200, 'title,author\nDune,Herbert')))
    const text = await apiText('/api/export/books')
    expect(text).toBe('title,author\nDune,Herbert')
  })

  it('apiText LANCIA ApiError con il message del body per 400 da una Response a lettura singola', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => singleReadResponse(400, { message: 'Export non disponibile' })))
    await expect(apiText('/api/export/books')).rejects.toThrow('Export non disponibile')
  })
})
