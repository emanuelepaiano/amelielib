import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { AssistantPage } from './AssistantPage'
import { renderWithProviders } from '../test/test-utils'
import { clearSession, setSession } from '../lib/auth'

type FetchCall = { url: string; init?: RequestInit }

function mockFetch(
  handler: (url: string, init?: RequestInit) => { status: number; body?: unknown }
): { calls: FetchCall[] } {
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
  return { calls }
}

function renderAssistant() {
  renderWithProviders(
    <MemoryRouter>
      <AssistantPage />
    </MemoryRouter>
  )
}

beforeEach(() => {
  vi.unstubAllGlobals()
  clearSession()
})

describe('AssistantPage (AG3: assistente AI)', () => {
  it('RENDER lo stato vuoto con l\'input e il tasto Invia disabilitato', () => {
    mockFetch(() => ({ status: 404, body: { message: 'Risorsa non trovata' } }))
    renderAssistant()

    expect(
      screen.getByText(
        "Fai una domanda sui libri, sugli iscritti o sui prestiti: l'assistente può anche eseguire operazioni sulla libreria."
      )
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Invia' })).toBeDisabled()
  })

  it('INVIA un messaggio e RENDER la risposta con i badge dei tool eseguiti', async () => {
    const { calls } = mockFetch(() => ({
      status: 200,
      body: { reply: 'Ci sono 3 libri disponibili.', actions: ['list_books'], conversationId: 'conv-1' }
    }))
    renderAssistant()

    fireEvent.change(screen.getByLabelText('Scrivi un messaggio…'), { target: { value: 'Quanti libri ci sono?' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))

    expect(await screen.findByText('Ci sono 3 libri disponibili.')).toBeInTheDocument()
    expect(screen.getByText('Quanti libri ci sono?')).toBeInTheDocument()
    expect(screen.getByText('Operazioni eseguite:')).toBeInTheDocument()
    expect(screen.getByText('list_books')).toBeInTheDocument()

    const call = calls.find(c => c.url === '/api/assistant/chat')
    expect(call).toBeDefined()
    expect(JSON.parse(call!.init!.body as string)).toEqual({ message: 'Quanti libri ci sono?' })
  })

  it('CONTINUA la conversazione riutilizzando il conversationId della risposta', async () => {
    const { calls } = mockFetch(() => ({
      status: 200,
      body: { reply: 'Fatto.', actions: [], conversationId: 'conv-42' }
    }))
    renderAssistant()

    const input = screen.getByLabelText('Scrivi un messaggio…')
    fireEvent.change(input, { target: { value: 'Primo messaggio' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))
    await screen.findByText('Fatto.')

    fireEvent.change(input, { target: { value: 'Secondo messaggio' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))

    // la mutazione è asincrona (TanStack): attendi la seconda chiamata
    await waitFor(() => {
      expect(calls.filter(c => c.url === '/api/assistant/chat')).toHaveLength(2)
    })
    const calls2 = calls.filter(c => c.url === '/api/assistant/chat')
    expect(JSON.parse(calls2[1].init!.body as string)).toEqual({
      message: 'Secondo messaggio',
      conversationId: 'conv-42'
    })
  })

  it('MOSTRA il banner "non configurato" quando l\'API risponde 503 (con link per gli ADMIN)', async () => {
    setSession({ token: 'tok-test', username: 'admin', role: 'ADMIN' })
    mockFetch(() => ({
      status: 503,
      body: {
        timestamp: '2026-11-29T19:00:00',
        status: 503,
        error: 'Service Unavailable',
        message: 'Nessun provider LLM configurato: imposta baseUrl, apiKey e model in Impostazioni → Avanzate.'
      }
    }))
    renderAssistant()

    fireEvent.change(screen.getByLabelText('Scrivi un messaggio…'), { target: { value: 'Ciao' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))

    expect(await screen.findByText('Assistente non configurato')).toBeInTheDocument()
    expect(screen.getByText('Vai alle impostazioni')).toBeInTheDocument()
  })

  it('NUOVA conversazione: azzera i messaggi e il banner', async () => {
    setSession({ token: 'tok-test', username: 'admin', role: 'ADMIN' })
    mockFetch(() => ({
      status: 503,
      body: { timestamp: '2026-11-29T19:00:00', status: 503, error: 'Service Unavailable', message: 'Nessun provider LLM configurato' }
    }))
    renderAssistant()

    fireEvent.change(screen.getByLabelText('Scrivi un messaggio…'), { target: { value: 'Ciao' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))
    await screen.findByText('Assistente non configurato')

    fireEvent.click(screen.getByRole('button', { name: 'Nuova conversazione' }))

    expect(screen.queryByText('Assistente non configurato')).not.toBeInTheDocument()
    expect(
      screen.getByText(
        "Fai una domanda sui libri, sugli iscritti o sui prestiti: l'assistente può anche eseguire operazioni sulla libreria."
      )
    ).toBeInTheDocument()
  })
})
