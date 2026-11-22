import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { Sidebar } from './sidebar'
import { renderWithProviders, page } from '../test/test-utils'
import { setSession } from '../lib/auth'

type FetchCall = { url: string; init?: RequestInit }

function mockFetch(brand: { name: string; tagline: string; logo: string | null }): FetchCall[] {
  const calls: FetchCall[] = []
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      calls.push({ url, init })
      let body: unknown
      if (url === '/api/brand') {
        body = brand
      } else if (url.startsWith('/api/books') || url.startsWith('/api/members') || url.startsWith('/api/loans')) {
        body = page(0, [])
      } else if (url === '/api/auth/me') {
        body = { username: 'admin', role: 'ADMIN', avatar: null }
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

function renderSidebar() {
  return renderWithProviders(
    <MemoryRouter>
      <Sidebar />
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

describe('Sidebar (AM13: brand dinamico da GET /api/brand)', () => {
  it('RENDER nome/slogan di default e il logo predefinito (icona, non <img>)', async () => {
    mockFetch({ name: 'Amelielib', tagline: 'la libreria di amelie', logo: null })
    const { container } = renderSidebar()

    expect(await screen.findByText('Amelielib')).toBeInTheDocument()
    expect(screen.getByText('la libreria di amelie')).toBeInTheDocument()
    expect(container.querySelector('img')).toBeNull()
  })

  it('RENDER logo PNG personalizzato, nome e slogan configurati', async () => {
    const logo = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAIAAAALmlHAAAAASUVORK5CYII='
    mockFetch({ name: 'Biblioteca Amalia', tagline: 'il mio catalogo', logo })
    const { container } = renderSidebar()

    // l'<img>' è decorativo (alt="") → query diretta sul container
    await waitFor(() => expect(container.querySelector('img')).not.toBeNull())
    expect(container.querySelector('img')).toHaveAttribute('src', logo)
    expect(screen.getByText('Biblioteca Amalia')).toBeInTheDocument()
    expect(screen.getByText('il mio catalogo')).toBeInTheDocument()
  })
})

describe('Sidebar (UX2: voce Guida nella zona utente)', () => {
  it('RENDER "Guida" nella zona utente, vicino a Profilo/Impostazioni e sopra Esci', async () => {
    mockFetch({ name: 'Amelielib', tagline: 'la libreria di amelie', logo: null })
    renderSidebar()

    const guida = await screen.findByText('Guida')
    const profilo = screen.getByText('Profilo')
    const esci = screen.getByText('Esci')
    // stessa zona utente: stesso container padre (la voce è un <a>, il testo è nel <span>)
    expect(guida.parentElement?.parentElement).toBe(profilo.parentElement?.parentElement)
    expect(guida.parentElement?.parentElement).toBe(esci.parentElement?.parentElement)
  })
})

describe('Sidebar (UX: ESCI come voce di menù con icona)', () => {
  it('RENDER "Esci" nella zona utente, sotto Impostazioni', async () => {
    mockFetch({ name: 'Amelielib', tagline: 'la libreria di amelie', logo: null })
    renderSidebar()

    const esci = await screen.findByText('Esci')
    // stessa zona utente della voce Impostazioni (la precede in ordine di rendering)
    const impostazioni = screen.getByText('Impostazioni')
    expect(esci.parentElement?.parentElement).toBe(impostazioni.parentElement?.parentElement)
  })

  it('INVOC il logout (POST /api/auth/logout) al click sulla voce Esci', async () => {
    const calls = mockFetch({ name: 'Amelielib', tagline: 'la libreria di amelie', logo: null })
    renderSidebar()

    fireEvent.click(await screen.findByText('Esci'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/auth/logout' && c.init?.method === 'POST')).toBe(true)
    })
  })
})
