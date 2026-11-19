import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { LocationsPage } from './LocationsPage'
import { renderWithProviders, page } from '../test/test-utils'

type FetchCall = { url: string; init?: RequestInit }

function mockFetch(
  handler: (url: string, init?: RequestInit) => { status: number; body?: unknown }
): { calls: FetchCall[]; fetchMock: ReturnType<typeof vi.fn> } {
  const calls: FetchCall[] = []
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    calls.push({ url, init })
    const r = handler(url, init)
    return {
      ok: r.status >= 200 && r.status < 300,
      status: r.status,
      json: async () => r.body
    } as unknown as Response
  })
  vi.stubGlobal('fetch', fetchMock)
  return { calls, fetchMock }
}

const locations = [
  { id: 1, name: 'Scaffale 3', corridor: 'Corridoio A', display: 'Corridoio A · Scaffale 3' },
  { id: 2, name: 'Ripiano 1', corridor: null, display: 'Ripiano 1' }
]

function locationsHandler(overrides?: (url: string, init?: RequestInit) => { status: number; body?: unknown } | undefined) {
  return (url: string, init?: RequestInit) => {
    if (overrides) {
      const r = overrides(url, init)
      if (r) return r
    }
    if (url.startsWith('/api/locations?')) return { status: 200, body: page(2, locations) }
    return { status: 404, body: { message: 'Risorsa non trovata' } }
  }
}

beforeEach(() => {
  vi.unstubAllGlobals()
})

describe('LocationsPage', () => {
  it('RENDER la tabella con le posizioni e la paginazione', async () => {
    mockFetch(locationsHandler())
    renderWithProviders(<LocationsPage />)

    // attesa asincrona del dato (la tabella è presente già in stato "Caricamento…")
    await screen.findByText('Scaffale 3')
    const table = screen.getByRole('table')
    const inTable = (text: string) => within(table).getByText(text)
    expect(inTable('Scaffale 3')).toBeInTheDocument()
    expect(inTable('Ripiano 1')).toBeInTheDocument()
    expect(inTable('Corridoio A')).toBeInTheDocument()
    // seconda posizione senza corridio → "—"
    expect(inTable('—')).toBeInTheDocument()
    expect(screen.getByText('Mostrando 1–2 di 2')).toBeInTheDocument()
  })

  it('CERCA con debounce (parametro q)', async () => {
    const { calls } = mockFetch(locationsHandler())
    renderWithProviders(<LocationsPage />)

    const input = await screen.findByLabelText('Cerca posizione')
    fireEvent.change(input, { target: { value: 'scaffale' } })
    await waitFor(() => {
      expect(calls.some(c => c.url.includes('q=scaffale'))).toBe(true)
    })
  })

  it('CREA una nuova posizione (POST /api/locations)', async () => {
    const created = { ...locations[0], id: 3 }
    const { calls } = mockFetch(
      locationsHandler((url, init) =>
        url === '/api/locations' && init?.method === 'POST' ? { status: 201, body: created } : undefined
      )
    )
    renderWithProviders(<LocationsPage />)

    fireEvent.click(await screen.findByText('Nuova posizione'))
    const dialog = await screen.findByRole('dialog')
    const inputs = dialog.querySelectorAll('input')
    fireEvent.change(inputs[0]!, { target: { value: 'Scaffale 9' } })
    fireEvent.change(inputs[1]!, { target: { value: 'Corridoio C' } })
    fireEvent.click(screen.getByText('Aggiungi'))

    await waitFor(() => {
      const post = calls.find(c => c.url === '/api/locations' && c.init?.method === 'POST')
      expect(post).toBeDefined()
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'POST')!.init!.body as string)
    expect(body.name).toBe('Scaffale 9')
    expect(body.corridor).toBe('Corridoio C')
    expect(await screen.findByText('Posizione creata')).toBeInTheDocument()
  })

  it('BLOCCA la creazione senza nome (validazione client)', async () => {
    const { calls } = mockFetch(locationsHandler())
    renderWithProviders(<LocationsPage />)

    fireEvent.click(await screen.findByText('Nuova posizione'))
    const dialog = await screen.findByRole('dialog')
    fireEvent.change(dialog.querySelectorAll('input')[1]!, { target: { value: 'Corridoio A' } })
    fireEvent.click(screen.getByText('Aggiungi'))

    expect(await screen.findByText('Dati mancanti')).toBeInTheDocument()
    expect(calls.some(c => c.init?.method === 'POST')).toBe(false)
  })

  it('GESTISCE il 400 sul delete (libri posizionati) con toast', async () => {
    mockFetch(
      locationsHandler((url, init) =>
        url === '/api/locations/1' && init?.method === 'DELETE'
          ? { status: 400, body: { message: 'Impossibile eliminare la posizione con ID 1: ci sono libri posizionati.' } }
          : undefined
      )
    )
    renderWithProviders(<LocationsPage />)

    const trashButtons = await screen.findAllByTitle('Elimina')
    fireEvent.click(trashButtons[0]!)
    await screen.findByText('Eliminare la posizione?')
    fireEvent.click(screen.getByText('Elimina'))

    expect(await screen.findByText('Impossibile eliminare')).toBeInTheDocument()
    expect(screen.getByText('Impossibile eliminare la posizione con ID 1: ci sono libri posizionati.')).toBeInTheDocument()
  })

  it('ELIMINA una posizione con conferma (DELETE)', async () => {
    const { calls } = mockFetch(
      locationsHandler((url, init) =>
        url === '/api/locations/2' && init?.method === 'DELETE' ? { status: 204 } : undefined
      )
    )
    renderWithProviders(<LocationsPage />)

    const trashButtons = await screen.findAllByTitle('Elimina')
    fireEvent.click(trashButtons[1]!)
    await screen.findByText('Eliminare la posizione?')
    fireEvent.click(screen.getByText('Elimina'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/locations/2' && c.init?.method === 'DELETE')).toBe(true)
    })
    expect(await screen.findByText('Posizione eliminata')).toBeInTheDocument()
  })
})
