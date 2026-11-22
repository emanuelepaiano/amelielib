import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { LoginPage } from './LoginPage'
import { renderWithProviders } from '../test/test-utils'

function mockFetch(
  handler: (url: string, init?: RequestInit) => { status: number; body?: unknown }
): ReturnType<typeof vi.fn> {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const r = handler(url, init)
    return {
      ok: r.status >= 200 && r.status < 300,
      status: r.status,
      json: async () => r.body
    } as unknown as Response
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function renderLogin() {
  return renderWithProviders(
    <MemoryRouter initialEntries={['/login']}>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/" element={<div>DASHBOARD OK</div>} />
      </Routes>
    </MemoryRouter>
  )
}

beforeEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('LoginPage (FE9)', () => {
  it('RENDER il form senza il hint delle credenziali di default (UX2)', () => {
    mockFetch(() => ({ status: 401, body: { message: 'n/a' } }))
    renderLogin()
    expect(screen.getByLabelText('Username')).toBeInTheDocument()
    expect(screen.getByLabelText('Password')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Accedi' })).toBeInTheDocument()
    // UX2: il suggerimento delle credenziali di default non è più mostrato
    expect(screen.queryByText(/Utente di default/)).not.toBeInTheDocument()
  })

  it('UX2c/S68: NON mostra più il nome dell\'autore; selettore di lingua presente', () => {
    mockFetch(() => ({ status: 401, body: { message: 'n/a' } }))
    renderLogin()
    // UX2c (S68): la firma dell'autore è stata rimossa dalla schermata di login
    expect(screen.queryByRole('link', { name: 'Emanuele Paiano' })).not.toBeInTheDocument()
    expect(screen.queryByText('Emanuele Paiano')).not.toBeInTheDocument()
    // selettore di lingua presente anche in schermata di login (FE10/UX2)
    expect(screen.getByLabelText('Seleziona lingua')).toBeInTheDocument()
  })

  it('MOSTRA il toast di errore con credenziali errate (401)', async () => {
    mockFetch(() => ({ status: 401, body: { message: 'Credenziali non valide' } }))
    renderLogin()
    fireEvent.change(screen.getByLabelText('Username'), { target: { value: 'admin' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'sbagliata' } })
    fireEvent.click(screen.getByRole('button', { name: 'Accedi' }))
    expect(await screen.findByText('Accesso negato')).toBeInTheDocument()
    expect(screen.getByText('Credenziali non valide')).toBeInTheDocument()
    // nessun redirect: restiamo in login
    expect(screen.getByRole('button', { name: 'Accedi' })).toBeInTheDocument()
  })

  it('AM14: RENDER il logo personalizzato e il nome configurati (GET /api/brand pubblico)', async () => {
    const logo = 'data:image/png;base64,AAAABBBB'
    mockFetch(url =>
      url === '/api/brand'
        ? { status: 200, body: { name: 'Biblioteca Amalia', tagline: 'il mio catalogo', logo } }
        : { status: 401, body: { message: 'n/a' } }
    )
    const { container } = renderLogin()
    expect(await screen.findByText('Biblioteca Amalia')).toBeInTheDocument()
    const img = container.querySelector('img')
    expect(img).not.toBeNull()
    expect(img).toHaveAttribute('src', logo)
  })

  it('AM14: SENZA logo configurato mostra l\'icona di default e il nome i18n', () => {
    mockFetch(url =>
      url === '/api/brand'
        ? { status: 200, body: { name: 'Amelielib', tagline: 'la libreria di amelie', logo: null } }
        : { status: 401, body: { message: 'n/a' } }
    )
    const { container } = renderLogin()
    expect(container.querySelector('img')).toBeNull()
    expect(screen.getByText('Amelielib')).toBeInTheDocument()
  })

  it('AL SUCCESSO salva la sessione e va alla dashboard', async () => {
    mockFetch(() => ({
      status: 200,
      body: { token: 'tok-1', username: 'admin', role: 'ADMIN', expiresAt: '2026-11-17T12:00:00' }
    }))
    renderLogin()
    fireEvent.change(screen.getByLabelText('Username'), { target: { value: 'admin' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'admin' } })
    fireEvent.click(screen.getByRole('button', { name: 'Accedi' }))
    expect(await screen.findByText('DASHBOARD OK')).toBeInTheDocument()
    const session = JSON.parse(localStorage.getItem('lib.auth.session') ?? '{}')
    expect(session.token).toBe('tok-1')
    expect(session.username).toBe('admin')
    expect(session.role).toBe('ADMIN')
  })
})
