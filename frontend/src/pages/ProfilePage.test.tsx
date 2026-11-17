import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { ProfilePage } from './ProfilePage'
import { renderWithProviders } from '../test/test-utils'
import { setSession } from '../lib/auth'

type FetchCall = { url: string; init?: RequestInit }

function mockFetch(
  handler: (url: string, init?: RequestInit) => { status: number; body?: unknown }
): FetchCall[] {
  const calls: FetchCall[] = []
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      calls.push({ url, init })
      const r = handler(url, init)
      return {
        ok: r.status >= 200 && r.status < 300,
        status: r.status,
        json: async () => r.body
      } as unknown as Response
    })
  )
  return calls
}

beforeEach(() => {
  setSession({ token: 'tok-1', username: 'maria', role: 'OPERATOR' })
})

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('ProfilePage (AM4, TAM4.4)', () => {
  it('RENDER i dati della sessione (username e ruolo)', async () => {
    mockFetch(() => ({ status: 200, body: null }))
    renderWithProviders(<ProfilePage />)

    expect(await screen.findByText('maria')).toBeInTheDocument()
    expect(screen.getByText('Operator')).toBeInTheDocument()
    expect(screen.getByText('Cambio password')).toBeInTheDocument()
  })

  it('CAMBIA la password (POST /api/auth/password) con toast di successo', async () => {
    const calls = mockFetch(
      (url, init) =>
        url === '/api/auth/password' && init?.method === 'POST'
          ? { status: 200, body: null }
          : { status: 404, body: { message: 'Risorsa non trovata' } }
    )
    renderWithProviders(<ProfilePage />)

    fireEvent.change(screen.getByLabelText('Password attuale'), { target: { value: 'vecchia' } })
    fireEvent.change(screen.getByLabelText('Nuova password'), { target: { value: 'nuova-123' } })
    fireEvent.change(screen.getByLabelText('Conferma nuova password'), { target: { value: 'nuova-123' } })
    fireEvent.click(screen.getByText('Salva'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/auth/password' && c.init?.method === 'POST')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'POST')!.init!.body as string)
    expect(body).toEqual({ oldPassword: 'vecchia', newPassword: 'nuova-123' })
    expect(await screen.findByText('Password aggiornata')).toBeInTheDocument()
  })

  it('GESTISCE il 401 (vecchia password errata) con toast del messaggio API', async () => {
    mockFetch(() => ({ status: 401, body: { message: 'Password attuale non corretta' } }))
    renderWithProviders(<ProfilePage />)

    fireEvent.change(screen.getByLabelText('Password attuale'), { target: { value: 'errata' } })
    fireEvent.change(screen.getByLabelText('Nuova password'), { target: { value: 'nuova-123' } })
    fireEvent.change(screen.getByLabelText('Conferma nuova password'), { target: { value: 'nuova-123' } })
    fireEvent.click(screen.getByText('Salva'))

    expect(await screen.findByText('Password attuale non corretta')).toBeInTheDocument()
  })

  it('BLOCCA la conferma non corrispondente senza chiamare l\'API', async () => {
    const calls = mockFetch(() => ({ status: 200, body: null }))
    renderWithProviders(<ProfilePage />)

    fireEvent.change(screen.getByLabelText('Password attuale'), { target: { value: 'vecchia' } })
    fireEvent.change(screen.getByLabelText('Nuova password'), { target: { value: 'nuova-123' } })
    fireEvent.change(screen.getByLabelText('Conferma nuova password'), { target: { value: 'diversa' } })
    fireEvent.click(screen.getByText('Salva'))

    expect(await screen.findByText('Le due nuove password non coincidono.')).toBeInTheDocument()
    expect(calls).toHaveLength(0)
  })
})
