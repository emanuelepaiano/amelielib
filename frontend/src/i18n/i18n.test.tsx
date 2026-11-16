import { afterEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { renderWithProviders } from '../test/test-utils'
import { Topbar } from '../components/topbar'
import { BooksPage } from '../pages/BooksPage'
import { translate, getStoredLang } from './index'

/** Mock generico: ogni GET /api/* risponde con una pagina vuota valida. */
function mockApiOk() {
  vi.stubGlobal(
    'fetch',
    vi.fn(async () =>
      ({
        ok: true,
        status: 200,
        json: async () =>
          ({ content: [], totalElements: 0, totalPages: 0, size: 5, number: 0, first: true, last: true, empty: true })
      }) as unknown as Response
    )
  )
}

/** Topbar (con selettore lingua) + pagina Libri: label univoche per gli assert. */
function renderApp() {
  return renderWithProviders(
    <MemoryRouter initialEntries={['/libri']}>
      <Topbar />
      <BooksPage />
    </MemoryRouter>
  )
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('i18n (FE10)', () => {
  it('DEFAULT è l\'italiano quando non c\'è scelta persistita', () => {
    mockApiOk()
    renderApp()
    expect(getStoredLang()).toBe('it')
    expect(screen.getByRole('heading', { name: 'Libri' })).toBeInTheDocument()
    expect(screen.getByText('Nuovo libro')).toBeInTheDocument()
  })

  it('CAMBIARE lingua nel selettore traduce le label della UI', async () => {
    mockApiOk()
    renderApp()
    expect(screen.getByRole('heading', { name: 'Libri' })).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Seleziona lingua'), { target: { value: 'en' } })
    expect(await screen.findByRole('heading', { name: 'Books' })).toBeInTheDocument()
    expect(await screen.findByText('New book')).toBeInTheDocument()
    expect(screen.queryByText('Nuovo libro')).not.toBeInTheDocument()
  })

  it('PERSISTE la scelta in localStorage e la ripristina al nuovo render', async () => {
    mockApiOk()
    const { unmount } = renderApp()
    fireEvent.change(screen.getByLabelText('Seleziona lingua'), { target: { value: 'en' } })
    await screen.findByText('New book')
    expect(localStorage.getItem('lib-lang')).toBe('en')
    unmount()

    renderApp()
    expect(await screen.findByRole('heading', { name: 'Books' })).toBeInTheDocument()
    expect(screen.queryByText('Nuovo libro')).not.toBeInTheDocument()
  })

  it('translate() interpola i parametri in entrambe le lingue', () => {
    expect(translate('it', 'common.showingRange', { from: 1, to: 5, total: 42 })).toBe('Mostrando 1–5 di 42')
    expect(translate('en', 'common.showingRange', { from: 1, to: 5, total: 42 })).toBe('Showing 1–5 of 42')
    expect(translate('it', 'books.createdMsg', { title: '1984' })).toBe('«1984» è disponibile per il prestito.')
    expect(translate('en', 'books.createdMsg', { title: '1984' })).toBe('“1984” is available to lend.')
  })
})
