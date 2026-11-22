import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { Topbar } from './topbar'
import { renderWithProviders } from '../test/test-utils'
import { setSession } from '../lib/auth'

type FetchCall = { url: string; init?: RequestInit }

function mockFetch(role: string): FetchCall[] {
  const calls: FetchCall[] = []
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      calls.push({ url, init })
      let body: unknown
      if (url === '/api/auth/me') {
        body = { username: 'admin', role, avatar: null }
      } else {
        body = { message: 'Risorsa non trovata' }
      }
      return {
        ok: true,
        status: 200,
        json: async () => body
      } as unknown as Response
    })
  )
  return calls
}

function renderTopbar() {
  return renderWithProviders(
    <MemoryRouter>
      <Topbar />
    </MemoryRouter>
  )
}

beforeEach(() => {
  setSession({ token: 'tok-1', username: 'admin', role: 'ADMIN' })
})

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('Topbar (UX1b: menu utente dall\'avatar — mobile logout)', () => {
  it('RENDER il menu con username/ruolo e le voci Profilo, Impostazioni ed Esci (ADMIN)', async () => {
    mockFetch('ADMIN')
    renderTopbar()

    fireEvent.click(await screen.findByLabelText('Menu'))

    // header con identità dell'utente (come nel footer sidebar)
    expect(screen.getByText('admin')).toBeInTheDocument()
    expect(screen.getByText('ADMIN')).toBeInTheDocument()
    expect(screen.getByText('Profilo')).toBeInTheDocument()
    expect(screen.getByText('Impostazioni')).toBeInTheDocument()
    // UX2: voce Guida vicino a Profilo/Impostazioni
    expect(screen.getByText('Guida')).toBeInTheDocument()
    expect(screen.getByText('Esci')).toBeInTheDocument()
  })

  it('NON mostra Impostazioni per un OPERATOR', async () => {
    setSession({ token: 'tok-1', username: 'maria', role: 'OPERATOR' })
    mockFetch('OPERATOR')
    renderTopbar()

    fireEvent.click(await screen.findByLabelText('Menu'))

    expect(await screen.findByText('Profilo')).toBeInTheDocument()
    // UX2: la guida è visibile anche agli OPERATOR (documentazione pubblica)
    expect(screen.getByText('Guida')).toBeInTheDocument()
    expect(screen.getByText('Esci')).toBeInTheDocument()
    expect(screen.queryByText('Impostazioni')).not.toBeInTheDocument()
  })

  it('INVOC il logout (POST /api/auth/logout) al click sulla voce Esci', async () => {
    const calls = mockFetch('ADMIN')
    renderTopbar()

    fireEvent.click(await screen.findByLabelText('Menu'))
    fireEvent.click(await screen.findByText('Esci'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/auth/logout' && c.init?.method === 'POST')).toBe(true)
    })
  })
})
