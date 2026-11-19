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

  it('FE11: CAMBIARE a una delle nuove lingue traduce le label della UI (fr/de)', async () => {
    mockApiOk()
    renderApp()
    fireEvent.change(screen.getByLabelText('Seleziona lingua'), { target: { value: 'fr' } })
    expect(await screen.findByRole('heading', { name: 'Livres' })).toBeInTheDocument()
    expect(await screen.findByText('Nouveau livre')).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Sélectionner la langue'), { target: { value: 'de' } })
    expect(await screen.findByRole('heading', { name: 'Bücher' })).toBeInTheDocument()
    expect(screen.queryByText('Livres')).not.toBeInTheDocument()
  })

  it('FE11: PERSISTE la scelta di una nuova lingua (ja) e la ripristina al nuovo render', async () => {
    mockApiOk()
    const { unmount } = renderApp()
    fireEvent.change(screen.getByLabelText('Seleziona lingua'), { target: { value: 'ja' } })
    await screen.findByText('新しい図書')
    expect(localStorage.getItem('lib-lang')).toBe('ja')
    unmount()

    renderApp()
    expect(await screen.findByRole('heading', { name: '図書' })).toBeInTheDocument()
    expect(screen.queryByText('Nuovo libro')).not.toBeInTheDocument()
  })

  it('FE12: CAMBIARE a una delle lingue nuove (ru) traduce le label della UI', async () => {
    mockApiOk()
    renderApp()
    fireEvent.change(screen.getByLabelText('Seleziona lingua'), { target: { value: 'ru' } })
    expect(await screen.findByRole('heading', { name: 'Книги' })).toBeInTheDocument()
    expect(await screen.findByText('Новая книга')).toBeInTheDocument()
    expect(screen.queryByText('Nuovo libro')).not.toBeInTheDocument()
  })

  it('FE12: PERSISTE la scelta di una lingua nuova (fa) e la ripristina al nuovo render', async () => {
    mockApiOk()
    const { unmount } = renderApp()
    fireEvent.change(screen.getByLabelText('Seleziona lingua'), { target: { value: 'fa' } })
    await screen.findByText('کتاب جدید')
    expect(localStorage.getItem('lib-lang')).toBe('fa')
    unmount()

    renderApp()
    expect(await screen.findByRole('heading', { name: 'کتاب‌ها' })).toBeInTheDocument()
    expect(screen.queryByText('Nuovo libro')).not.toBeInTheDocument()
  })

  it('FE11: getStoredLang rifiuta un valore non valido e torna a it', () => {
    localStorage.setItem('lib-lang', 'pt')
    expect(getStoredLang()).toBe('it')
    localStorage.setItem('lib-lang', 'ar')
    expect(getStoredLang()).toBe('ar')
    localStorage.setItem('lib-lang', 'ru')
    expect(getStoredLang()).toBe('ru')
  })

  it('translate() interpola i parametri nelle 10 lingue', () => {
    expect(translate('it', 'common.showingRange', { from: 1, to: 5, total: 42 })).toBe('Mostrando 1–5 di 42')
    expect(translate('en', 'common.showingRange', { from: 1, to: 5, total: 42 })).toBe('Showing 1–5 of 42')
    expect(translate('fr', 'common.showingRange', { from: 1, to: 5, total: 42 })).toBe('Affichage de 1 à 5 sur 42')
    expect(translate('es', 'common.showingRange', { from: 1, to: 5, total: 42 })).toBe('Mostrando 1–5 de 42')
    expect(translate('de', 'common.showingRange', { from: 1, to: 5, total: 42 })).toBe('1–5 von 42')
    expect(translate('zh', 'common.showingRange', { from: 1, to: 5, total: 42 })).toBe('显示第 1–5 条，共 42 条')
    expect(translate('ja', 'common.showingRange', { from: 1, to: 5, total: 42 })).toBe('42件中 1–5件を表示')
    expect(translate('ar', 'common.showingRange', { from: 1, to: 5, total: 42 })).toBe('عرض 1–5 من 42')
    expect(translate('ru', 'common.showingRange', { from: 1, to: 5, total: 42 })).toBe('Показано 1–5 из 42')
    expect(translate('fa', 'common.showingRange', { from: 1, to: 5, total: 42 })).toBe('نمایش 1–5 از 42')
    expect(translate('it', 'books.createdMsg', { title: '1984' })).toBe('«1984» è disponibile per il prestito.')
    expect(translate('en', 'books.createdMsg', { title: '1984' })).toBe('“1984” is available to lend.')
    expect(translate('fr', 'books.createdMsg', { title: '1984' })).toBe('«1984» est disponible à l\'emprunt.')
    expect(translate('ar', 'loans.createdMsg', { title: '1984', name: 'Sara', date: '15/11/2026' })).toBe('«1984» أُعير إلى Sara · الاستحقاق 15/11/2026.')
    expect(translate('ru', 'books.createdMsg', { title: '1984' })).toBe('«1984» доступна для выдачи.')
    expect(translate('fa', 'loans.createdMsg', { title: '1984', name: 'Sara', date: '15/11/2026' })).toBe('«1984» به Sara تحویل شد · سقف 15/11/2026.')
  })
})
