import { beforeEach, describe, expect, it, vi } from 'vitest'
import { act, fireEvent, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { LoansPage } from './LoansPage'
import { addDaysISO } from '../lib/format'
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

const loans = [
  {
    id: 2,
    bookId: 4,
    memberId: 3,
    bookTitle: 'Cent\'anni di solitudine',
    memberName: 'Luca Bianchi',
    locationName: 'Corridoio A · Scaffale 3',
    checkoutDate: '2026-10-26',
    dueDate: '2026-11-09',
    returnDate: null,
    status: 'PENDING',
    overdue: true
  },
  {
    id: 4,
    bookId: 1,
    memberId: 5,
    bookTitle: 'La Divina Commedia',
    memberName: 'Sara Greco',
    locationName: null,
    checkoutDate: '2026-10-06',
    dueDate: '2026-10-20',
    returnDate: '2026-11-15',
    status: 'RETURNED',
    overdue: false
  }
]

// UX3: dettagli per i popup (GET /api/books/{id} e GET /api/members/{id})
const bookDetail = {
  id: 4,
  title: 'Cent\'anni di solitudine',
  author: 'Gabriel García Márquez',
  isbn: '9788804090760',
  publishedDate: '1967-04-27',
  genre: 'Romanzo',
  language: 'Spagnolo',
  status: 'CHECKED_OUT',
  copies: 2,
  availableCopies: 0,
  locationName: 'Corridoio A · Scaffale 3',
  description: 'La storia di famiglia dei Buendía a Macondo.'
}
const memberDetail = {
  id: 3,
  firstName: 'Luca',
  lastName: 'Bianchi',
  email: 'luca.bianchi@esempio.it',
  phone: '+39 333 1234567',
  street: 'Via Roma 1',
  zipCode: '00100',
  city: 'Roma',
  province: 'RM',
  registrationDate: '2026-01-15',
  active: true
}

const availBook = { id: 5, title: 'Il piccolo principe', author: 'A. de Saint-Exupéry', status: 'AVAILABLE', copies: 1, availableCopies: 1 }
const activeMember = { id: 1, firstName: 'Maria', lastName: 'Rossi', email: 'm.rossi@esempio.it', active: true }

function loansHandler(overrides?: (url: string, init?: RequestInit) => { status: number; body?: unknown } | undefined) {
  return (url: string, init?: RequestInit) => {
    if (overrides) {
      const r = overrides(url, init)
      if (r) return r
    }
    if (url.startsWith('/api/loans?')) return { status: 200, body: page(2, loans) }
    if (url.startsWith('/api/books?')) return { status: 200, body: page(1, [availBook]) }
    if (url.startsWith('/api/members?')) return { status: 200, body: page(1, [activeMember]) }
    return { status: 404, body: { message: 'Risorsa non trovata' } }
  }
}

/** AM9: sonda la posizione corrente del router per verificare lo sync URL↔filtri. */
function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{location.pathname}{location.search}</div>
}

function renderLoans(initialEntry = '/prestiti') {
  return renderWithProviders(
    <MemoryRouter initialEntries={[initialEntry]}>
      <LocationProbe />
      <LoansPage />
    </MemoryRouter>
  )
}

/** Apre il dialog di check-out: il form dipende dalle query books/members. */
async function openNewLoanDialog(calls: FetchCall[]) {
  await waitFor(() => {
    expect(calls.some(c => c.url.startsWith('/api/books?'))).toBe(true)
    expect(calls.some(c => c.url.startsWith('/api/members?'))).toBe(true)
  })
  // lascia a React di processare le query risolte
  await act(async () => {})
  fireEvent.click(screen.getByText('Nuovo prestito'))
}

/** Digitando una query nel combobox e cliccando l'opzione, seleziona l'elemento. */
async function pickComboboxOption(ariaLabel: string, query: string, optionName: string) {
  const input = screen.getByRole('combobox', { name: ariaLabel })
  fireEvent.focus(input)
  fireEvent.change(input, { target: { value: query } })
  fireEvent.click(await screen.findByRole('option', { name: optionName }))
}

beforeEach(() => {
  vi.unstubAllGlobals()
})

describe('LoansPage', () => {
  it('RENDER la tabella prestiti con badge (scaduto/restituito)', async () => {
    mockFetch(loansHandler())
    renderLoans()

    expect(await screen.findByText("Cent'anni di solitudine")).toBeInTheDocument()
    const table = screen.getByRole('table')
    // 'Restituito' compare anche come header di colonna: scopa alla tabella
    // e verifica che ci sia almeno 1 badge oltre all'header
    expect(within(table).getAllByText('Restituito').length).toBeGreaterThanOrEqual(2)
    expect(within(table).getByText('Scaduto')).toBeInTheDocument()
    expect(screen.getByText('Luca Bianchi')).toBeInTheDocument()
    // AM10: toolbar export CSV (solo export: l'import dei prestiti non è previsto)
    expect(screen.getByRole('button', { name: 'Esporta CSV' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Importa CSV' })).not.toBeInTheDocument()
  })

  it('CERCA prestiti per libro o iscritto con debounce (parametro q)', async () => {
    const filtered = page(1, [loans[0]])
    const { calls } = mockFetch(
      loansHandler((url) =>
        url.startsWith('/api/loans?') && url.includes('q=solitudine') ? { status: 200, body: filtered } : undefined
      )
    )
    renderLoans()

    const input = await screen.findByLabelText('Cerca prestito')
    fireEvent.change(input, { target: { value: 'solitudine' } })
    await waitFor(() => {
      expect(calls.some(c => c.url.startsWith('/api/loans?') && c.url.includes('q=solitudine'))).toBe(true)
    })
    // dopo il refetch filtrato resta solo il prestito corrispondente
    await waitFor(() => {
      expect(screen.queryByText('La Divina Commedia')).toBeNull()
    })
    expect(screen.getByText("Cent'anni di solitudine")).toBeInTheDocument()
  })

  it('RESTITUISCE un prestito (POST /api/loans/{id}/return) con toast', async () => {
    const returned = { ...loans[0], status: 'RETURNED', returnDate: addDaysISO(0), overdue: false }
    const { calls } = mockFetch(
      loansHandler((url, init) =>
        url === '/api/loans/2/return' && init?.method === 'POST' ? { status: 200, body: returned } : undefined
      )
    )
    renderLoans()

    fireEvent.click(await screen.findByText('Rendi'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/loans/2/return' && c.init?.method === 'POST')).toBe(true)
    })
    expect(await screen.findByText('Prestito restituito')).toBeInTheDocument()
    expect(screen.getByText("«Cent'anni di solitudine» torna disponibile.")).toBeInTheDocument()
  })

  it('CREA un prestito con libro disponibile e iscritto attivo (POST /api/loans)', async () => {
    const created = {
      id: 9,
      bookId: 5,
      bookTitle: 'Il piccolo principe',
      memberName: 'Maria Rossi',
      checkoutDate: addDaysISO(0),
      dueDate: addDaysISO(14),
      returnDate: null,
      status: 'PENDING',
      overdue: false
    }
    const { calls } = mockFetch(
      loansHandler((url, init) =>
        url === '/api/loans' && init?.method === 'POST' ? { status: 201, body: created } : undefined
      )
    )
    renderLoans()

    // il form usa le query books/members: attendi che i dati arrivino
    await screen.findByText("Cent'anni di solitudine")
    await openNewLoanDialog(calls)

    await screen.findByRole('dialog')
    await pickComboboxOption('Cerca libro', 'principe', 'Il piccolo principe — A. de Saint-Exupéry')
    await pickComboboxOption('Cerca iscritto', 'Maria', 'Maria Rossi')
    fireEvent.click(screen.getByText('Consegna'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/loans' && c.init?.method === 'POST')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'POST')!.init!.body as string)
    expect(body.bookId).toBe(5)
    expect(body.memberId).toBe(1)
    // B-29: scadenza vuota → non invia dueDate (l'API usa la durata predefinita configurata)
    expect(body.dueDate).toBeUndefined()
    expect(await screen.findByText('Prestito creato')).toBeInTheDocument()
  })

  it('CREA un prestito con data di scadenza esplicita (POST /api/loans, dueDate nel body)', async () => {
    const created = {
      id: 10,
      bookId: 5,
      bookTitle: 'Il piccolo principe',
      memberName: 'Maria Rossi',
      checkoutDate: addDaysISO(0),
      dueDate: '2026-12-01',
      returnDate: null,
      status: 'PENDING',
      overdue: false
    }
    const { calls } = mockFetch(
      loansHandler((url, init) =>
        url === '/api/loans' && init?.method === 'POST' ? { status: 201, body: created } : undefined
      )
    )
    renderLoans()

    await screen.findByText("Cent'anni di solitudine")
    await openNewLoanDialog(calls)

    const dialog = await screen.findByRole('dialog')
    await pickComboboxOption('Cerca libro', 'principe', 'Il piccolo principe — A. de Saint-Exupéry')
    await pickComboboxOption('Cerca iscritto', 'Maria', 'Maria Rossi')
    const dueInput = dialog.querySelector('input[type="date"]') as HTMLInputElement
    fireEvent.change(dueInput, { target: { value: '2026-12-01' } })
    fireEvent.click(screen.getByText('Consegna'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/loans' && c.init?.method === 'POST')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'POST')!.init!.body as string)
    expect(body.dueDate).toBe('2026-12-01')
    expect(await screen.findByText('Prestito creato')).toBeInTheDocument()
  })

  it('ESCLUDE dalla modale i libri senza copie disponibili (FE7)', async () => {
    const exhausted = { id: 6, title: 'Dune', author: 'Frank Herbert', status: 'CHECKED_OUT', copies: 2, availableCopies: 0 }
    const { calls } = mockFetch(
      loansHandler((url) =>
        url.startsWith('/api/books?') ? { status: 200, body: page(2, [availBook, exhausted]) } : undefined
      )
    )
    renderLoans()

    await screen.findByText("Cent'anni di solitudine")
    await openNewLoanDialog(calls)
    await screen.findByRole('dialog')

    // il libro con 0 copie disponibili non compare tra le opzioni
    const bookInput = screen.getByRole('combobox', { name: 'Cerca libro' })
    fireEvent.focus(bookInput)
    fireEvent.change(bookInput, { target: { value: 'Dune' } })
    await waitFor(() => {
      expect(screen.queryByRole('option', { name: 'Dune — Frank Herbert' })).toBeNull()
    })

    // quello con una copia disponibile sì
    const input = screen.getByRole('combobox', { name: 'Cerca libro' })
    fireEvent.change(input, { target: { value: 'principe' } })
    expect(await screen.findByRole('option', { name: 'Il piccolo principe — A. de Saint-Exupéry' })).toBeInTheDocument()
  })

  it('GESTISCE il 400 sul check-out (es. libro non disponibile) con toast', async () => {
    const { calls } = mockFetch(
      loansHandler((url, init) =>
        url === '/api/loans' && init?.method === 'POST'
          ? { status: 400, body: { message: 'Il libro con ID 5 non è disponibile.' } }
          : undefined
      )
    )
    renderLoans()

    await screen.findByText("Cent'anni di solitudine")
    await openNewLoanDialog(calls)

    await screen.findByRole('dialog')
    await pickComboboxOption('Cerca libro', 'principe', 'Il piccolo principe — A. de Saint-Exupéry')
    await pickComboboxOption('Cerca iscritto', 'Maria', 'Maria Rossi')
    fireEvent.click(screen.getByText('Consegna'))

    expect(await screen.findByText('400 — Prestito non valido')).toBeInTheDocument()
    expect(screen.getByText('Il libro con ID 5 non è disponibile.')).toBeInTheDocument()
  })

  // ---- AM9 (TAM9.2): i filtri status/overdue sono letti dall'URL e lo aggiornano ----

  it('LEGGE i filtri status/overdue dall\'URL e li applica', async () => {
    const { calls } = mockFetch(loansHandler())
    renderLoans('/prestiti?status=PENDING&overdue=true')

    // la richiesta iniziale porta già i parametri letti dall'URL
    await waitFor(() => {
      expect(
        calls.some(c => c.url.startsWith('/api/loans?') && c.url.includes('status=PENDING') && c.url.includes('overdue=true'))
      ).toBe(true)
    })
    // i selettori riflettono i valori dell'URL
    expect(screen.getByLabelText('Filtra per stato')).toHaveValue('PENDING')
    expect(screen.getByLabelText('Filtra per scadenza')).toHaveValue('yes')
  })

  it('AGGIORNA l\'URL quando cambiano i filtri status/overdue (sync bidirezionale)', async () => {
    const { calls } = mockFetch(loansHandler())
    renderLoans()

    const statusSelect = await screen.findByLabelText('Filtra per stato')
    const overdueSelect = screen.getByLabelText('Filtra per scadenza')
    fireEvent.change(statusSelect, { target: { value: 'PENDING' } })
    fireEvent.change(overdueSelect, { target: { value: 'yes' } })
    await waitFor(() => {
      expect(screen.getByTestId('location').textContent).toBe('/prestiti?status=PENDING&overdue=true')
    })

    // riportando a "tutti" i parametri vengono rimossi dall'URL
    fireEvent.change(statusSelect, { target: { value: 'ALL' } })
    fireEvent.change(overdueSelect, { target: { value: 'ALL' } })
    await waitFor(() => {
      expect(screen.getByTestId('location').textContent).toBe('/prestiti')
    })
    await waitFor(() => {
      const listCalls = calls.filter(c => c.url.startsWith('/api/loans?'))
      const last = listCalls.at(-1)!
      expect(last.url).not.toContain('status=')
      expect(last.url).not.toContain('overdue=')
    })
  })

  // ---- LE1: estensione del prestito (POST /api/loans/{id}/extend) ----

  it('ESTENDE un prestito attivo (POST /api/loans/{id}/extend) con toast', async () => {
    const extended = { ...loans[0], dueDate: '2026-12-01', overdue: false }
    const { calls } = mockFetch(
      loansHandler((url, init) =>
        url === '/api/loans/2/extend' && init?.method === 'POST' ? { status: 200, body: extended } : undefined
      )
    )
    renderLoans()

    // solo le righe PENDING hanno il pulsante Estendi
    fireEvent.click(await screen.findByText('Estendi'))
    const dialog = await screen.findByRole('dialog')
    // preimpostato con la scadenza attuale; si cambia con la nuova data
    const dueInput = dialog.querySelector('input[type="date"]') as HTMLInputElement
    expect(dueInput.value).toBe('2026-11-09')
    fireEvent.change(dueInput, { target: { value: '2026-12-01' } })
    fireEvent.click(screen.getByText('Conferma'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/loans/2/extend' && c.init?.method === 'POST')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.url === '/api/loans/2/extend')!.init!.body as string)
    expect(body.dueDate).toBe('2026-12-01')
    expect(await screen.findByText('Scadenza aggiornata')).toBeInTheDocument()
    // it-IT: day/month 2 cifre separate da "/" (Intl.DateTimeFormat)
    expect(screen.getByText("La scadenza del prestito «Cent'anni di solitudine» è stata aggiornata a 01/12/2026.")).toBeInTheDocument()
  })

  it('GESTISCE il 400 sull’estensione (prestito già scaduto) con toast e dialog aperto', async () => {
    const { calls } = mockFetch(
      loansHandler((url, init) =>
        url === '/api/loans/2/extend' && init?.method === 'POST'
          ? { status: 400, body: { message: 'Non è possibile estendere un prestito già scaduto.' } }
          : undefined
      )
    )
    renderLoans()

    fireEvent.click(await screen.findByText('Estendi'))
    await screen.findByRole('dialog')
    fireEvent.click(screen.getByText('Conferma'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/loans/2/extend' && c.init?.method === 'POST')).toBe(true)
    })
    expect(await screen.findByText('Errore')).toBeInTheDocument()
    expect(screen.getByText('Non è possibile estendere un prestito già scaduto.')).toBeInTheDocument()
    // il dialog resta aperto per consentire la correzione
    expect(screen.getByRole('dialog')).toBeInTheDocument()
  })

  // ---- AM8: pulsante Localizza (popover con la posizione del libro) ----

  it('LOCALIZZA un prestito: il popover mostra la posizione del libro', async () => {
    mockFetch(loansHandler())
    renderLoans()

    await screen.findByText("Cent'anni di solitudine")
    const rows = screen.getAllByRole('row')
    fireEvent.click(within(rows[1]).getByText('Localizza'))

    expect(await screen.findByText('Corridoio A · Scaffale 3')).toBeInTheDocument()
  })

  it('LOCALIZZA un prestito senza posizione: il popover mostra il messaggio di fallback', async () => {
    mockFetch(loansHandler())
    renderLoans()

    await screen.findByText('La Divina Commedia')
    const rows = screen.getAllByRole('row')
    fireEvent.click(within(rows[2]).getByText('Localizza'))

    expect(await screen.findByText('Posizione non registrata')).toBeInTheDocument()
  })

  // ---- UX3: popup informazioni libro/iscritto (click su titolo e nome) ----

  it('APRE il popup informazioni libro al click sul titolo (GET /api/books/{id})', async () => {
    const { calls } = mockFetch(
      loansHandler((url) =>
        url === '/api/books/4' ? { status: 200, body: bookDetail } : undefined
      )
    )
    renderLoans()

    await screen.findByText("Cent'anni di solitudine")
    fireEvent.click(screen.getByRole('button', { name: "Apri le informazioni sul libro Cent'anni di solitudine" }))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/books/4')).toBe(true)
    })
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText('Gabriel García Márquez')).toBeInTheDocument()
    expect(within(dialog).getByText('9788804090760')).toBeInTheDocument()
    expect(within(dialog).getByText('Romanzo')).toBeInTheDocument()
    expect(within(dialog).getByText('0/2')).toBeInTheDocument()
    expect(within(dialog).getByText('In prestito')).toBeInTheDocument()
    expect(within(dialog).getByText('Corridoio A · Scaffale 3')).toBeInTheDocument()
    expect(within(dialog).getByText('La storia di famiglia dei Buendía a Macondo.')).toBeInTheDocument()
  })

  it('APRE il popup informazioni iscritto al click sul nome (contatti + indirizzo)', async () => {
    const { calls } = mockFetch(
      loansHandler((url) =>
        url === '/api/members/3' ? { status: 200, body: memberDetail } : undefined
      )
    )
    renderLoans()

    await screen.findByText('Luca Bianchi')
    fireEvent.click(screen.getByRole('button', { name: "Apri le informazioni sull'iscritto Luca Bianchi" }))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/members/3')).toBe(true)
    })
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText('luca.bianchi@esempio.it')).toBeInTheDocument()
    expect(within(dialog).getByText('+39 333 1234567')).toBeInTheDocument()
    expect(within(dialog).getByText('Attivo')).toBeInTheDocument()
    expect(within(dialog).getByText('Via Roma 1')).toBeInTheDocument()
    expect(within(dialog).getByText('00100')).toBeInTheDocument()
    expect(within(dialog).getByText('Roma')).toBeInTheDocument()
    expect(within(dialog).getByText('RM')).toBeInTheDocument()
  })

  it('MOSTRA la fallback quando l\'iscritto non ha indirizzo registrato', async () => {
    const memberNoAddress = { ...memberDetail, id: 5, street: null, zipCode: null, city: null, province: null }
    mockFetch(
      loansHandler((url) =>
        url === '/api/members/5' ? { status: 200, body: memberNoAddress } : undefined
      )
    )
    renderLoans()

    await screen.findByText('Sara Greco')
    fireEvent.click(screen.getByRole('button', { name: "Apri le informazioni sull'iscritto Sara Greco" }))

    const dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByText('Indirizzo non registrato')).toBeInTheDocument()
  })
})
