import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { ProfilePage } from './ProfilePage'
import { renderWithProviders } from '../test/test-utils'
import { setSession } from '../lib/auth'

type FetchCall = { url: string; init?: RequestInit }

/** Stub FileReader deterministico: `readAsDataURL` fa fire `onload` con `result` fissato. */
function stubFileReader(result: string) {
  vi.stubGlobal(
    'FileReader',
    class {
      onload: (() => void) | null = null
      result: unknown = result
      readAsDataURL = vi.fn(() => setTimeout(() => this.onload?.(), 0))
    }
  )
}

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
    // l'unica chiamata permessa è la GET /api/auth/me della sezione avatar
    expect(calls.every(c => c.url === '/api/auth/me')).toBe(true)
  })

  it('AV1: RENDER l\'iniziale quando non c\'è avatar', async () => {
    mockFetch(() => ({ status: 200, body: null }))
    renderWithProviders(<ProfilePage />)

    expect(await screen.findByText('Cambia avatar')).toBeInTheDocument()
    expect(screen.getByText('M')).toBeInTheDocument()
  })

  it('AV1: RENDER l\'immagine avatar quando presente', async () => {
    mockFetch(url =>
      url === '/api/auth/me'
        ? { status: 200, body: { username: 'maria', role: 'OPERATOR', avatar: 'data:image/png;base64,AAAA' } }
        : { status: 200, body: null }
    )
    const view = renderWithProviders(<ProfilePage />)

    expect(await screen.findByText('Cambia avatar')).toBeInTheDocument()
    await waitFor(() => {
      expect(view.container.querySelector('img')?.getAttribute('src')).toBe('data:image/png;base64,AAAA')
    })
  })

  it('AV1: CARICA l\'avatar (PUT /api/auth/avatar) con toast di successo', async () => {
    stubFileReader('data:image/png;base64,AAAA')
    const calls = mockFetch((url, init) => {
      if (url === '/api/auth/me') return { status: 200, body: { username: 'maria', role: 'OPERATOR', avatar: null } }
      if (url === '/api/auth/avatar' && init?.method === 'PUT') return { status: 204, body: undefined }
      return { status: 404, body: { message: 'Risorsa non trovata' } }
    })
    const view = renderWithProviders(<ProfilePage />)
    const input = view.container.querySelector('input[type="file"]') as HTMLInputElement
    fireEvent.change(input, { target: { files: [new File([new ArrayBuffer(64)], 'x.png', { type: 'image/png' })] } })

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/auth/avatar' && c.init?.method === 'PUT')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.url === '/api/auth/avatar')!.init!.body as string)
    expect(body).toEqual({ avatar: 'data:image/png;base64,AAAA' })
    expect(await screen.findByText('Avatar aggiornato')).toBeInTheDocument()
  })

  it('AV1: BLOCCA un\'immagine di tipo non supportato senza chiamare l\'API', async () => {
    const calls = mockFetch(() => ({ status: 200, body: null }))
    const view = renderWithProviders(<ProfilePage />)
    const input = view.container.querySelector('input[type="file"]') as HTMLInputElement
    fireEvent.change(input, { target: { files: [new File([new ArrayBuffer(8)], 'x.svg', { type: 'image/svg+xml' })] } })

    expect(await screen.findByText('Immagine non valida')).toBeInTheDocument()
    expect(calls.some(c => c.url.startsWith('/api/auth/avatar'))).toBe(false)
  })

  it('AV1: BLOCCA un\'immagine oltre 256 KB senza chiamare l\'API', async () => {
    const calls = mockFetch(() => ({ status: 200, body: null }))
    const view = renderWithProviders(<ProfilePage />)
    const input = view.container.querySelector('input[type="file"]') as HTMLInputElement
    fireEvent.change(input, { target: { files: [new File([new ArrayBuffer(300 * 1024)], 'x.png', { type: 'image/png' })] } })

    expect(await screen.findByText('Immagine non valida')).toBeInTheDocument()
    expect(calls.some(c => c.url.startsWith('/api/auth/avatar'))).toBe(false)
  })

  it('AV1: RIMOVI l\'avatar (DELETE /api/auth/avatar) con toast di successo', async () => {
    const calls = mockFetch((url, init) => {
      if (url === '/api/auth/me') return { status: 200, body: { username: 'maria', role: 'OPERATOR', avatar: 'data:image/png;base64,AAAA' } }
      if (url === '/api/auth/avatar' && init?.method === 'DELETE') return { status: 204, body: undefined }
      return { status: 404, body: { message: 'Risorsa non trovata' } }
    })
    renderWithProviders(<ProfilePage />)

    fireEvent.click(await screen.findByText('Rimuovi avatar'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/auth/avatar' && c.init?.method === 'DELETE')).toBe(true)
    })
    expect(await screen.findByText('Avatar rimosso')).toBeInTheDocument()
  })
})
