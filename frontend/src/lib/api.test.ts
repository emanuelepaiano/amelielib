import { describe, expect, it, vi } from 'vitest'
import { api, ApiError } from './api'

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
})
