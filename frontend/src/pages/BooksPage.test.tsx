import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { BooksPage } from './BooksPage'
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

const books = [
  { id: 1, title: 'Il nome della rosa', author: 'Umberto Eco', isbn: '978-88-04-33993-4', publishedDate: '1980-04-01', genre: 'Romanzo', status: 'AVAILABLE', copies: 2, availableCopies: 1, language: 'Italiano', description: 'Un thriller in un monastero medioevale.', locationId: 1, locationName: 'Corridoio A · Scaffale 3', tags: ['classico', 'mistero'] },
  { id: 2, title: '1984', author: 'George Orwell', isbn: '978-88-04-54802-6', publishedDate: '1949-06-08', genre: 'Distopia', status: 'CHECKED_OUT', copies: 1, availableCopies: 0, language: 'English', description: null, locationId: null, locationName: null, tags: [] }
]

const locations = [
  { id: 1, name: 'Scaffale 3', corridor: 'Corridoio A', display: 'Corridoio A · Scaffale 3' },
  { id: 2, name: 'Ripiano 1', corridor: null, display: 'Ripiano 1' }
]

// AM15: tag per il filtro della pagina e il campo chip del form
const tags = [
  { id: 1, name: 'classico', bookCount: 1 },
  { id: 2, name: 'mistero', bookCount: 1 }
]

function booksHandler(overrides?: (url: string, init?: RequestInit) => { status: number; body?: unknown } | undefined) {
  return (url: string, init?: RequestInit) => {
    if (overrides) {
      const r = overrides(url, init)
      if (r) return r
    }
    if (url.startsWith('/api/books?')) return { status: 200, body: page(2, books) }
    if (url.startsWith('/api/books/') && init?.method === 'GET') return { status: 200, body: books[0] }
    // AM7: posizioni per il filtro e il combobox del form
    if (url.startsWith('/api/locations?')) return { status: 200, body: page(2, locations) }
    // AM15: tag per il filtro e il campo chip del form
    if (url.startsWith('/api/tags?')) return { status: 200, body: page(2, tags) }
    return { status: 404, body: { message: 'Risorsa non trovata' } }
  }
}

/** AM9: sonda la posizione corrente del router per verificare lo sync URL↔filtri. */
function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{location.pathname}{location.search}</div>
}

function renderBooks(initialEntry = '/libri') {
  return renderWithProviders(
    <MemoryRouter initialEntries={[initialEntry]}>
      <LocationProbe />
      <BooksPage />
    </MemoryRouter>
  )
}

beforeEach(() => {
  vi.unstubAllGlobals()
  // la dimensione di pagina è persistita in localStorage: parti sempre dal default
  localStorage.clear()
})

describe('BooksPage', () => {
  it('RENDER la tabella con i libri e la paginazione', async () => {
    mockFetch(booksHandler())
    renderBooks()

    expect(await screen.findByText('Il nome della rosa')).toBeInTheDocument()
    const table = screen.getByRole('table')
    expect(screen.getByText('Umberto Eco')).toBeInTheDocument()
    // AM10: toolbar export/import CSV
    expect(screen.getByRole('button', { name: 'Esporta CSV' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Importa CSV' })).toBeInTheDocument()
    // 'Disponibile' compare anche come <option> del filtro: scopa alla tabella
    const inTable = (text: string) => within(table).getByText(text)
    expect(inTable('Disponibile')).toBeInTheDocument()
    expect(inTable('In prestito')).toBeInTheDocument()
    // FE7: colonna Copie mostra disponibile/totale
    expect(inTable('1/2')).toBeInTheDocument()
    expect(inTable('0/1')).toBeInTheDocument()
    // AM6: colonna Descrizione (il secondo libro la mostra come "—")
    expect(inTable('Un thriller in un monastero medioevale.')).toBeInTheDocument()
    // FE8: colonna Lingua
    expect(inTable('Italiano')).toBeInTheDocument()
    expect(inTable('English')).toBeInTheDocument()
    // AM7: colonna Posizione (display composto per il primo libro)
    expect(inTable('Corridoio A · Scaffale 3')).toBeInTheDocument()
    expect(screen.getByText('Mostrando 1–2 di 2')).toBeInTheDocument()
  })

  it('CERCA per titolo con debounce (parametro title)', async () => {
    const { calls } = mockFetch(booksHandler())
    renderBooks()

    const input = await screen.findByLabelText('Cerca per titolo o descrizione')
    fireEvent.change(input, { target: { value: 'rosa' } })
    await waitFor(() => {
      expect(calls.some(c => c.url.includes('title=rosa'))).toBe(true)
    })
  })

  it('FILTRA per lingua (parametro language, debounce 300 ms)', async () => {
    const { calls } = mockFetch(booksHandler())
    renderBooks()

    const input = await screen.findByLabelText('Filtra per lingua')
    fireEvent.change(input, { target: { value: 'ita' } })
    await waitFor(() => {
      expect(calls.some(c => c.url.includes('language=ita'))).toBe(true)
    })
  })

  it('FILTRA per genere (parametro genre, debounce 300 ms)', async () => {
    const { calls } = mockFetch(booksHandler())
    renderBooks()

    const input = await screen.findByLabelText('Filtra per genere')
    fireEvent.change(input, { target: { value: 'rom' } })
    await waitFor(() => {
      expect(calls.some(c => c.url.includes('genre=rom'))).toBe(true)
    })
  })

  it('FILTRA per posizione (parametro locationId, combobox con ricerca)', async () => {
    const { calls } = mockFetch(booksHandler())
    renderBooks()

    const combo = await screen.findByLabelText('Filtra per posizione')
    fireEvent.change(combo, { target: { value: 'scaffale' } })
    fireEvent.click(await screen.findByRole('option', { name: /Scaffale 3/ }))

    await waitFor(() => {
      expect(calls.some(c => c.url.includes('locationId=1'))).toBe(true)
    })
  })

  it('SELEZIONA una posizione nel form (locationId nel body POST)', async () => {
    const created = { ...books[0], id: 3, locationId: 1, locationName: 'Corridoio A · Scaffale 3' }
    const { calls } = mockFetch(
      booksHandler((url, init) =>
        url === '/api/books' && init?.method === 'POST' ? { status: 201, body: created } : undefined
      )
    )
    renderBooks()

    fireEvent.click(await screen.findByText('Nuovo libro'))
    const dialog = await screen.findByRole('dialog')
    const inputs = dialog.querySelectorAll('input')
    fireEvent.change(inputs[0]!, { target: { value: 'Novo titolo' } })
    fireEvent.change(inputs[1]!, { target: { value: 'Autore X' } })
    // AM7: combobox posizione — digita e seleziona l'opzione
    const combo = dialog.querySelector('input[role="combobox"]')!
    fireEvent.change(combo, { target: { value: 'scaffale' } })
    fireEvent.click(await screen.findByRole('option', { name: /Scaffale 3/ }))
    fireEvent.click(screen.getByText('Aggiungi'))

    await waitFor(() => {
      expect(calls.some(c => c.init?.method === 'POST')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'POST')!.init!.body as string)
    expect(body.locationId).toBe(1)
    expect(await screen.findByText('Libro aggiunto')).toBeInTheDocument()
  })

  it('FILTRA per stato (parametro status)', async () => {
    const { calls } = mockFetch(booksHandler())
    renderBooks()

    const select = await screen.findByLabelText('Filtra per stato')
    fireEvent.change(select, { target: { value: 'AVAILABLE' } })
    await waitFor(() => {
      expect(calls.some(c => c.url.includes('status=AVAILABLE'))).toBe(true)
    })
  })

  // ---- AM9 (TAM9.2): il filtro stato è letto dall'URL e lo aggiorna ----

  it('LEGGE il filtro stato dall\'URL (?status=AVAILABLE) e lo applica', async () => {
    const { calls } = mockFetch(booksHandler())
    renderBooks('/libri?status=AVAILABLE')

    // la richiesta iniziale porta già il parametro letto dall'URL
    await waitFor(() => {
      expect(calls.some(c => c.url.startsWith('/api/books?') && c.url.includes('status=AVAILABLE'))).toBe(true)
    })
    // il selettore riflette il valore dell'URL
    const select = screen.getByLabelText('Filtra per stato')
    expect(select).toHaveValue('AVAILABLE')
  })

  it('AGGIORNA l\'URL quando cambia il filtro stato (sync bidirezionale)', async () => {
    const { calls } = mockFetch(booksHandler())
    renderBooks()

    const select = await screen.findByLabelText('Filtra per stato')
    fireEvent.change(select, { target: { value: 'AVAILABLE' } })
    await waitFor(() => {
      expect(screen.getByTestId('location').textContent).toBe('/libri?status=AVAILABLE')
    })

    // riportando a "tutti" il parametro viene rimosso dall'URL
    fireEvent.change(select, { target: { value: 'ALL' } })
    await waitFor(() => {
      expect(screen.getByTestId('location').textContent).toBe('/libri')
    })
    await waitFor(() => {
      const listCalls = calls.filter(c => c.url.startsWith('/api/books?'))
      expect(listCalls.at(-1)!.url).not.toContain('status=')
    })
  })

  it('CREA un nuovo libro (POST /api/books, stato AVAILABLE)', async () => {
    const created = { ...books[0], id: 3 }
    const { calls } = mockFetch(
      booksHandler((url, init) =>
        url === '/api/books' && init?.method === 'POST' ? { status: 201, body: created } : undefined
      )
    )
    renderBooks()

    fireEvent.click(await screen.findByText('Nuovo libro'))
    const dialog = await screen.findByRole('dialog')
    fireEvent.change(dialog.querySelector('input')!, { target: { value: 'Novo titolo' } })
    const inputs = dialog.querySelectorAll('input')
    fireEvent.change(inputs[1]!, { target: { value: 'Autore X' } })
    // FE8: campo Lingua (ultimo input del form)
    fireEvent.change(inputs[6]!, { target: { value: 'Italiano' } })
    // AM6: campo Descrizione (textarea)
    fireEvent.change(dialog.querySelector('textarea')!, { target: { value: 'Descrizione di prova' } })
    fireEvent.click(screen.getByText('Aggiungi'))

    await waitFor(() => {
      const post = calls.find(c => c.url === '/api/books' && c.init?.method === 'POST')
      expect(post).toBeDefined()
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'POST')!.init!.body as string)
    expect(body.title).toBe('Novo titolo')
    expect(body.author).toBe('Autore X')
    expect(body.language).toBe('Italiano')
    expect(body.description).toBe('Descrizione di prova')
    expect(body.status).toBe('AVAILABLE')
    expect(await screen.findByText('Libro aggiunto')).toBeInTheDocument()
  })

  it('BLOCCA la creazione senza titolo/autore (validazione client)', async () => {
    const { calls } = mockFetch(booksHandler())
    renderBooks()

    fireEvent.click(await screen.findByText('Nuovo libro'))
    const dialog = await screen.findByRole('dialog')
    const inputs = dialog.querySelectorAll('input')
    fireEvent.change(inputs[1]!, { target: { value: 'Solo autore' } })
    fireEvent.click(screen.getByText('Aggiungi'))

    expect(await screen.findByText('Dati mancanti')).toBeInTheDocument()
    expect(calls.some(c => c.init?.method === 'POST')).toBe(false)
  })

  it('ELIMINA un libro con conferma (DELETE)', async () => {
    const { calls } = mockFetch(
      booksHandler((url, init) =>
        url === '/api/books/1' && init?.method === 'DELETE' ? { status: 204 } : undefined
      )
    )
    renderBooks()

    const trashButtons = await screen.findAllByTitle('Elimina')
    fireEvent.click(trashButtons[0]!)
    await screen.findByText('Eliminare il libro?')
    fireEvent.click(screen.getByText('Elimina'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/books/1' && c.init?.method === 'DELETE')).toBe(true)
    })
    expect(await screen.findByText('Libro eliminato')).toBeInTheDocument()
  })

  it('ORDINA per colonna con click sull\'header (ciclo asc → desc → nessuno, azzera la pagina)', async () => {
    const many = Array.from({ length: 12 }, (_, i) => ({
      id: i + 1,
      title: `Titolo ${String(i + 1).padStart(2, '0')}`,
      author: 'Autore X',
      isbn: null,
      publishedDate: null,
      genre: null,
      status: 'AVAILABLE' as const,
      copies: 1,
      availableCopies: 1
    }))
    const { calls } = mockFetch(booksHandler(url =>
      url.startsWith('/api/books?') ? { status: 200, body: page(12, many) } : undefined
    ))
    renderBooks()
    await screen.findByText('Titolo 01')

    // attesi il debounce di ricerca iniziale (300 ms) che azzera la pagina
    await new Promise(r => setTimeout(r, 400))

    const lastListParams = () =>
      new URLSearchParams([...calls].reverse().find(c => c.url.startsWith('/api/books?'))!.url.split('?')[1])

    // naviga alla seconda pagina (size 5 → 3 pagine)
    fireEvent.click(screen.getByRole('button', { name: 'Pagina successiva' }))
    await waitFor(() => expect(lastListParams().get('page')).toBe('1'))

    // 1° click sull'header "Titolo": sort=title,asc e pagina a 0
    fireEvent.click(screen.getByRole('button', { name: /titolo/i }))
    await waitFor(() => {
      expect(lastListParams().get('sort')).toBe('title,asc')
      expect(lastListParams().get('page')).toBe('0')
    })

    // 2° click: ordine invertito
    fireEvent.click(screen.getByRole('button', { name: /titolo/i }))
    await waitFor(() => expect(lastListParams().get('sort')).toBe('title,desc'))

    // 3° click: ordine rimosso
    fireEvent.click(screen.getByRole('button', { name: /titolo/i }))
    await waitFor(() => expect(lastListParams().get('sort')).toBeNull())
  })

  // ---- righe per pagina: selettore nella barra di paginazione (size condiviso) ----

  it('CAMBIA il numero di righe per pagina (selettore → param size, azzera la pagina)', async () => {
    const { calls } = mockFetch(booksHandler())
    renderBooks()

    const select = await screen.findByLabelText('Elementi per pagina')
    expect(select).toHaveValue('5')
    fireEvent.change(select, { target: { value: '10' } })
    await waitFor(() => {
      expect(calls.some(c => c.url.startsWith('/api/books?') && c.url.includes('size=10'))).toBe(true)
    })
    // la scelta è persistita per le prossime visite
    expect(localStorage.getItem('lib-page-size')).toBe('10')
  })

  it('LEGGE la dimensione di pagina persistita (localStorage) all\'apertura', async () => {
    const { calls } = mockFetch(booksHandler())
    localStorage.setItem('lib-page-size', '25')
    renderBooks()

    const select = screen.getByLabelText('Elementi per pagina')
    expect(select).toHaveValue('25')
    await waitFor(() => {
      expect(calls.some(c => c.url.startsWith('/api/books?') && c.url.includes('size=25'))).toBe(true)
    })
  })

  it('GESTISCE il 400 sul delete (prestiti associati) con toast', async () => {
    mockFetch(
      booksHandler((url, init) =>
        url === '/api/books/2' && init?.method === 'DELETE'
          ? { status: 400, body: { message: 'Impossibile eliminare il libro con ID 2: ha prestiti associati.' } }
          : undefined
      )
    )
    renderBooks()

    // elimina il secondo libro (CHECKED_OUT)
    const trashButtons = await screen.findAllByTitle('Elimina')
    fireEvent.click(trashButtons[1]!)
    await screen.findByText('Eliminare il libro?')
    fireEvent.click(screen.getByText('Elimina'))

    expect(await screen.findByText('Impossibile eliminare')).toBeInTheDocument()
    expect(screen.getByText('Impossibile eliminare il libro con ID 2: ha prestiti associati.')).toBeInTheDocument()
  })

  // AM15: tag — colonna, filtro e campo chip del form
  it('MOSTRA i tag del libro nella colonna Tag (badge)', async () => {
    mockFetch(booksHandler())
    renderBooks()

    // attende il caricamento dei libri, poi ispeziona la tabella
    expect(await screen.findByText('Il nome della rosa')).toBeInTheDocument()
    const table = screen.getByRole('table')
    // il primo libro ha due tag: un badge per nome
    expect(within(table).getByText('classico')).toBeInTheDocument()
    expect(within(table).getByText('mistero')).toBeInTheDocument()
  })

  it('FILTRA per tag (parametro `tag`, combobox con ricerca)', async () => {
    const { calls } = mockFetch(booksHandler())
    renderBooks()

    const combo = await screen.findByLabelText('Filtra per tag')
    fireEvent.change(combo, { target: { value: 'class' } })
    fireEvent.click(await screen.findByRole('option', { name: /classico/ }))

    await waitFor(() => {
      expect(calls.some(c => c.url.includes('tag=classico'))).toBe(true)
    })
  })

  it('CREA un tag nuovo dal form (POST /api/tags) e lo include nel body del libro', async () => {
    const created = { ...books[0], id: 3, tags: ['fantasy'] }
    const { calls } = mockFetch(
      booksHandler((url, init) => {
        if (url === '/api/tags' && init?.method === 'POST') return { status: 201, body: { id: 10, name: 'fantasy', bookCount: 0 } }
        if (url === '/api/books' && init?.method === 'POST') return { status: 201, body: created }
        return undefined
      })
    )
    renderBooks()

    fireEvent.click(await screen.findByText('Nuovo libro'))
    const dialog = await screen.findByRole('dialog')
    const inputs = dialog.querySelectorAll('input')
    fireEvent.change(inputs[0]!, { target: { value: 'Novo titolo' } })
    fireEvent.change(inputs[1]!, { target: { value: 'Autore X' } })
    // digita un nome che non esiste e premi Invio → POST /api/tags
    const tagInput = dialog.querySelector('input[aria-label="Cerca o crea un tag"]')!
    fireEvent.change(tagInput, { target: { value: 'fantasy' } })
    fireEvent.keyDown(tagInput, { key: 'Enter' })

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/tags' && c.init?.method === 'POST')).toBe(true)
    })
    // il chip appare nel campo (dentro il dialog, non nella tabella)
    expect(await within(dialog).findByText('fantasy')).toBeInTheDocument()

    fireEvent.click(screen.getByText('Aggiungi'))
    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/books' && c.init?.method === 'POST')).toBe(true)
    })
    const post = calls.find(c => c.url === '/api/books' && c.init?.method === 'POST')!
    const body = JSON.parse(post.init!.body as string)
    expect(body.tags).toEqual(['fantasy'])
  })

  it('AGGIUNGE un tag esistente dal suggerimento (senza POST /api/tags)', async () => {
    const created = { ...books[0], id: 3, tags: ['classico'] }
    const { calls } = mockFetch(
      booksHandler((url, init) =>
        url === '/api/books' && init?.method === 'POST' ? { status: 201, body: created } : undefined
      )
    )
    renderBooks()

    fireEvent.click(await screen.findByText('Nuovo libro'))
    const dialog = await screen.findByRole('dialog')
    const inputs = dialog.querySelectorAll('input')
    fireEvent.change(inputs[0]!, { target: { value: 'Novo titolo' } })
    fireEvent.change(inputs[1]!, { target: { value: 'Autore X' } })
    // digita un prefisso e clicca il suggerimento (tag già esistente)
    const tagInput = dialog.querySelector('input[aria-label="Cerca o crea un tag"]')!
    fireEvent.change(tagInput, { target: { value: 'class' } })
    fireEvent.click(await screen.findByRole('option', { name: /classico/ }))

    // il chip appare nel campo (dentro il dialog, non nella tabella)
    expect(await within(dialog).findByText('classico')).toBeInTheDocument()

    fireEvent.click(screen.getByText('Aggiungi'))
    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/books' && c.init?.method === 'POST')).toBe(true)
    })
    const post = calls.find(c => c.url === '/api/books' && c.init?.method === 'POST')!
    const body = JSON.parse(post.init!.body as string)
    expect(body.tags).toEqual(['classico'])
    // il tag già esisteva: nessun POST /api/tags
    expect(calls.some(c => c.url === '/api/tags' && c.init?.method === 'POST')).toBe(false)
  })
})
