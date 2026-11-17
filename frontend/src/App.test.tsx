import { afterEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import App from './App'
import { renderWithProviders, page } from './test/test-utils'
import { setSession } from './lib/auth'

/** Mock generico: ogni GET /api/* risponde con una pagina valida. */
function mockApiOk() {
  vi.stubGlobal(
    'fetch',
    vi.fn(async () =>
      ({
        ok: true,
        status: 200,
        json: async () =>
          page(1, [{ id: 1, title: 'Dune', author: 'Frank Herbert', status: 'AVAILABLE', copies: 1, availableCopies: 1 }])
      }) as unknown as Response
    )
  )
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('App (FE9: guard rotte)', () => {
  it('REDIRIGE a /login senza sessione', async () => {
    mockApiOk()
    renderWithProviders(
      <MemoryRouter initialEntries={['/']}>
        <App />
      </MemoryRouter>
    )
    expect(await screen.findByText('Accedi')).toBeInTheDocument()
  })

  it('MOSTRA la dashboard se la sessione è attiva', async () => {
    setSession({ token: 'tok-1', username: 'admin', role: 'ADMIN' })
    mockApiOk()
    renderWithProviders(
      <MemoryRouter initialEntries={['/']}>
        <App />
      </MemoryRouter>
    )
    expect(await screen.findByText('Libri in catalogo')).toBeInTheDocument()
  })

  it('AM4: MOSTRA la voce Impostazioni solo al ruolo ADMIN', async () => {
    setSession({ token: 'tok-1', username: 'admin', role: 'ADMIN' })
    mockApiOk()
    renderWithProviders(
      <MemoryRouter initialEntries={['/']}>
        <App />
      </MemoryRouter>
    )
    // la voce compare nella sidebar e nella bottom nav mobile (entrambe nel DOM)
    expect((await screen.findAllByText('Impostazioni')).length).toBeGreaterThanOrEqual(1)
  })

  it('AM4: NASCONDE la voce Impostazioni per il ruolo OPERATOR', async () => {
    setSession({ token: 'tok-2', username: 'maria', role: 'OPERATOR' })
    mockApiOk()
    renderWithProviders(
      <MemoryRouter initialEntries={['/']}>
        <App />
      </MemoryRouter>
    )
    expect(await screen.findByText('Libri in catalogo')).toBeInTheDocument()
    expect(screen.queryAllByText('Impostazioni')).toHaveLength(0)
  })

  it('AM4: REDIRIGE un OPERATOR da /impostazioni alla dashboard (toast 403)', async () => {
    setSession({ token: 'tok-2', username: 'maria', role: 'OPERATOR' })
    mockApiOk()
    renderWithProviders(
      <MemoryRouter initialEntries={['/impostazioni']}>
        <App />
      </MemoryRouter>
    )
    expect(await screen.findByText('Accesso non autorizzato')).toBeInTheDocument()
    expect(await screen.findByText('Libri in catalogo')).toBeInTheDocument()
  })

  it('AV1: MOSTRA l\'avatar dell\'utente nel footer sidebar', async () => {
    setSession({ token: 'tok-4', username: 'admin', role: 'ADMIN' })
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string) => {
        if (url === '/api/auth/me') {
          return {
            ok: true,
            status: 200,
            json: async () => ({ username: 'admin', role: 'ADMIN', avatar: 'data:image/png;base64,AAAA' })
          } as unknown as Response
        }
        return {
          ok: true,
          status: 200,
          json: async () =>
            page(1, [{ id: 1, title: 'Dune', author: 'Frank Herbert', status: 'AVAILABLE', copies: 1, availableCopies: 1 }])
        } as unknown as Response
      })
    )
    const view = renderWithProviders(
      <MemoryRouter initialEntries={['/']}>
        <App />
      </MemoryRouter>
    )

    expect(await screen.findByText('Libri in catalogo')).toBeInTheDocument()
    await waitFor(() => {
      expect(view.container.querySelector('img')?.getAttribute('src')).toBe('data:image/png;base64,AAAA')
    })
  })

  it('AM4 (TAM4.4): MOSTRA la pagina Profilo a tutti i ruoli', async () => {
    setSession({ token: 'tok-3', username: 'maria', role: 'OPERATOR' })
    mockApiOk()
    renderWithProviders(
      <MemoryRouter initialEntries={['/profilo']}>
        <App />
      </MemoryRouter>
    )
    // voce di navigazione (sidebar + bottom nav mobile) e form cambio password
    expect((await screen.findAllByText('Profilo')).length).toBeGreaterThanOrEqual(1)
    expect((await screen.findAllByText('maria')).length).toBeGreaterThanOrEqual(1)
    expect(screen.getByText('Cambio password')).toBeInTheDocument()
  })
})
