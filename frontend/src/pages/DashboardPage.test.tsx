import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { DashboardPage } from './DashboardPage'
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
    id: 7,
    bookId: 8,
    bookTitle: 'I promessi sposi',
    memberName: 'Luca Bianchi',
    checkoutDate: '2026-11-14',
    dueDate: '2026-11-28',
    returnDate: null,
    status: 'PENDING',
    overdue: false
  },
  {
    id: 2,
    bookId: 4,
    bookTitle: 'Cent\'anni di solitudine',
    memberName: 'Luca Bianchi',
    checkoutDate: '2026-10-26',
    dueDate: '2026-11-09',
    returnDate: null,
    status: 'PENDING',
    overdue: true
  },
  {
    id: 4,
    bookId: 1,
    bookTitle: 'La Divina Commedia',
    memberName: 'Sara Greco',
    checkoutDate: '2026-10-06',
    dueDate: '2026-10-20',
    returnDate: '2026-11-15',
    status: 'RETURNED',
    overdue: false
  }
]

function dashboardHandler(opts?: { totalBooks?: number; available?: number; loanList?: unknown[] }) {
  const totalBooks = opts?.totalBooks ?? 10
  const available = opts?.available ?? 4
  const loanList = opts?.loanList ?? loans
  return (url: string) => {
    if (url.startsWith('/api/books?') && url.includes('status=AVAILABLE')) {
      return { status: 200, body: page(available, [], 1) }
    }
    if (url.startsWith('/api/books?')) {
      return { status: 200, body: page(totalBooks, [], 1) }
    }
    if (url.startsWith('/api/loans?')) {
      return { status: 200, body: page(loanList.length, loanList, 200) }
    }
    return { status: 404, body: { message: 'Risorsa non trovata' } }
  }
}

/** AM9: sonda la posizione corrente del router per verificare le navigazioni. */
function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{location.pathname}{location.search}</div>
}

function renderDashboard() {
  return renderWithProviders(
    <MemoryRouter initialEntries={['/']}>
      <LocationProbe />
      <DashboardPage />
    </MemoryRouter>
  )
}

beforeEach(() => {
  vi.unstubAllGlobals()
})

describe('DashboardPage', () => {
  it('MOSTRA i contatori e le scadenze aperte', async () => {
    mockFetch(dashboardHandler())
    renderDashboard()

    // contatori (i valori arrivano asincronamente con le query)
    expect(await screen.findByText('10')).toBeInTheDocument()
    expect(await screen.findByText('4')).toBeInTheDocument()
    expect(await screen.findByText('2')).toBeInTheDocument()
    expect(screen.getByText('1')).toBeInTheDocument()

    // scadenze aperte (il titolo compare sia in "recenti" che in "attenzione")
    expect(screen.getAllByText('Cent\'anni di solitudine').length).toBeGreaterThanOrEqual(1)
    expect(await screen.findByText('restato a Luca Bianchi · scaduto il 09/11/2026')).toBeInTheDocument()

    // recenti: il più recente in testa
    expect(screen.getByText('I promessi sposi')).toBeInTheDocument()
  })

  it('MOSTRA "nessuna scadenza aperta" quando non ci sono overdue', async () => {
    const noOverdue = loans.filter(l => !l.overdue)
    mockFetch(dashboardHandler({ loanList: noOverdue }))
    renderDashboard()

    expect(await screen.findByText('Nessuna scadenza aperta 🎉')).toBeInTheDocument()
  })

  // ---- AM9 (TAM9.1): le card/pannelli sono scorciatoie che navigano con i filtri in URL ----

  it('NAVIGA dalla card "Disponibili" a /libri?status=AVAILABLE', async () => {
    mockFetch(dashboardHandler())
    renderDashboard()
    await screen.findByText('10')

    fireEvent.click(await screen.findByRole('button', { name: /Disponibili/ }))
    await waitFor(() => {
      expect(screen.getByTestId('location').textContent).toBe('/libri?status=AVAILABLE')
    })
  })

  it('NAVIGA dalla card "Scaduti" a /prestiti?status=PENDING&overdue=true', async () => {
    mockFetch(dashboardHandler())
    renderDashboard()
    await screen.findByText('10')

    fireEvent.click(await screen.findByRole('button', { name: /Scaduti/ }))
    await waitFor(() => {
      expect(screen.getByTestId('location').textContent).toBe('/prestiti?status=PENDING&overdue=true')
    })
  })

  it('NAVIGA dai pannelli "Prestiti recenti" e "Attenzione" a /prestiti (e scaduti)', async () => {
    mockFetch(dashboardHandler())
    renderDashboard()
    await screen.findByText('10')

    fireEvent.click(await screen.findByRole('button', { name: /Prestiti recenti/ }))
    await waitFor(() => {
      expect(screen.getByTestId('location').textContent).toBe('/prestiti')
    })

    fireEvent.click(await screen.findByRole('button', { name: /Attenzione/ }))
    await waitFor(() => {
      expect(screen.getByTestId('location').textContent).toBe('/prestiti?status=PENDING&overdue=true')
    })
  })
})
