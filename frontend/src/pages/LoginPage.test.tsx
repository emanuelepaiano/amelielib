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
  it('RENDER il form con il hint delle credenziali di default', () => {
    mockFetch(() => ({ status: 401, body: { message: 'n/a' } }))
    renderLogin()
    expect(screen.getByLabelText('Username')).toBeInTheDocument()
    expect(screen.getByLabelText('Password')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Accedi' })).toBeInTheDocument()
    expect(screen.getByText(/Utente di default/)).toBeInTheDocument()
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
