import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { CsvToolbar } from './csv-toolbar'
import { renderWithProviders } from '../test/test-utils'

type FetchCall = { url: string; init?: RequestInit }

function mockFetch(
  handler: (url: string, init?: RequestInit) => { status: number; body?: unknown; text?: string }
): { calls: FetchCall[]; fetchMock: ReturnType<typeof vi.fn> } {
  const calls: FetchCall[] = []
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    calls.push({ url, init })
    const r = handler(url, init)
    return {
      ok: r.status >= 200 && r.status < 300,
      status: r.status,
      text: async () => r.text ?? (r.body !== undefined ? JSON.stringify(r.body) : ''),
      json: async () => r.body
    } as unknown as Response
  })
  vi.stubGlobal('fetch', fetchMock)
  return { calls, fetchMock }
}

const BOOKS_CSV =
  '\uFEFFtitle,author,isbn,publishedDate,genre,language,copies,status,description,location\n' +
  'Dune,Herbert,978-3,1965-08-01,,English,1,AVAILABLE,,\n' +
  'Il Nome della Rosa,Eco,978-88-04,1980-10-04,Romanzo,Italiano,2,CHECKED_OUT,,\n'

function csvFile(name: string, text: string): File {
  return new File([text], name, { type: 'text/csv' })
}

function fileInput(): HTMLInputElement {
  const input = document.querySelector('input[type="file"]')
  if (!input) throw new Error('file input assente')
  return input as HTMLInputElement
}

beforeEach(() => {
  vi.unstubAllGlobals()
  // jsdom non implementa URL.createObjectURL né la navigazione dell'anchor
  Object.assign(URL, {
    createObjectURL: vi.fn(() => 'blob:fake'),
    revokeObjectURL: vi.fn()
  })
})

function renderToolbar(table: 'books' | 'members' | 'loans', importable = false) {
  return renderWithProviders(<CsvToolbar table={table} importable={importable} />)
}

describe('CsvToolbar', () => {
  it('RENDER mostra Esporta CSV e (se importable) Importa CSV', () => {
    renderToolbar('books', true)
    expect(screen.getByRole('button', { name: 'Esporta CSV' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Importa CSV' })).toBeInTheDocument()
  })

  it('RENDER senza import: solo Esporta CSV', () => {
    renderToolbar('loans')
    expect(screen.getByRole('button', { name: 'Esporta CSV' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Importa CSV' })).not.toBeInTheDocument()
  })

  it('EXPORT scarica il file CSV (fetch /api/export/books + toast)', async () => {
    const { calls } = mockFetch(url =>
      url.startsWith('/api/export/books') ? { status: 200, text: BOOKS_CSV } : { status: 404, body: { message: 'x' } }
    )
    renderToolbar('books')

    fireEvent.click(screen.getByRole('button', { name: 'Esporta CSV' }))

    expect(await screen.findByText('Export CSV')).toBeInTheDocument() // toast titolo
    expect(screen.getByText('Il file CSV è stato scaricato.')).toBeInTheDocument() // toast messaggio
    expect(calls.some(c => c.url === '/api/export/books')).toBe(true)
  })

  it('EXPORT in errore mostra il messaggio dell\'API in un toast', async () => {
    mockFetch(() => ({ status: 500, body: { message: 'Server in manutenzione' } }))
    renderToolbar('books')

    fireEvent.click(screen.getByRole('button', { name: 'Esporta CSV' }))

    expect(await screen.findByText('Server in manutenzione')).toBeInTheDocument()
  })

  it('IMPORT apre il dialog con il conteggio delle righe e conferma', async () => {
    const { calls } = mockFetch((url, init) => {
      if (url.startsWith('/api/import/books') && init?.body instanceof FormData) {
        return { status: 200, body: { imported: 2 } }
      }
      return { status: 404, body: { message: 'x' } }
    })
    renderToolbar('books', true)

    fireEvent.change(fileInput(), { target: { files: [csvFile('libri.csv', BOOKS_CSV)] } })

    // dialog di conferma con il conteggio righe (2 righe di dati dopo l'intestazione)
    expect(await screen.findByText('Importare il CSV?')).toBeInTheDocument()
    expect(screen.getByText('Il file libri.csv contiene 2 righe. Le righe verranno aggiunte con ID riassegnati; se anche una riga è invalida nessuna viene importata.')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Importa' }))

    expect(await screen.findByText('CSV importato')).toBeInTheDocument()
    expect(screen.getByText('2 righe importate.')).toBeInTheDocument()
    expect(calls.some(c => c.url === '/api/import/books' && c.init?.body instanceof FormData)).toBe(true)
    await waitFor(() => expect(screen.queryByText('Importare il CSV?')).not.toBeInTheDocument())
  })

  it('IMPORT riga invalida → toast con il messaggio dell\'API e dialog aperto', async () => {
    mockFetch(() => ({
      status: 400,
      body: { message: 'Import CSV non valido: Riga 2: title mancante' }
    }))
    renderToolbar('books', true)

    fireEvent.change(fileInput(), { target: { files: [csvFile('libri.csv', BOOKS_CSV)] } })
    await screen.findByText('Importare il CSV?')

    fireEvent.click(screen.getByRole('button', { name: 'Importa' }))

    expect(await screen.findByText('Import CSV non valido: Riga 2: title mancante')).toBeInTheDocument()
    // il dialog resta aperto: l'utente può correggere e riprovare
    expect(screen.getByText('Importare il CSV?')).toBeInTheDocument()
  })

  it('IMPORT file senza righe di dati → toast "File vuoto" e nessun dialog', async () => {
    mockFetch(() => ({ status: 404, body: { message: 'x' } }))
    renderToolbar('books', true)

    fireEvent.change(fileInput(), { target: { files: [csvFile('vuoto.csv', 'title,author\n')] } })

    expect(await screen.findByText('File vuoto')).toBeInTheDocument()
    expect(screen.queryByText('Importare il CSV?')).not.toBeInTheDocument()
  })
})
