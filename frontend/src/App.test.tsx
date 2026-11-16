import { afterEach, describe, expect, it, vi } from 'vitest'
import { screen } from '@testing-library/react'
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
})
