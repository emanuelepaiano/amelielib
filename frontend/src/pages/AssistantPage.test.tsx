import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { AssistantPage } from './AssistantPage'
import { renderWithProviders } from '../test/test-utils'
import { clearSession, setSession } from '../lib/auth'

type FetchCall = { url: string; init?: RequestInit }

/** Flusso SSE: eventi `event: <name>\ndata: <json>\n\n` (come il backend ST1). */
function sseBody(events: Array<{ event: string; data: unknown }>): ReadableStream<Uint8Array> {
  const encoder = new TextEncoder()
  return new ReadableStream({
    start(controller) {
      for (const e of events) {
        controller.enqueue(encoder.encode(`event: ${e.event}\ndata: ${JSON.stringify(e.data)}\n\n`))
      }
      controller.close()
    }
  })
}

function mockFetch(
  handler: (url: string, init?: RequestInit) => { status: number; body?: unknown; stream?: ReadableStream<Uint8Array> }
): { calls: FetchCall[] } {
  const calls: FetchCall[] = []
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    calls.push({ url, init })
    const r = handler(url, init)
    return {
      ok: r.status >= 200 && r.status < 300,
      status: r.status,
      body: r.stream,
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

describe('AssistantPage (AG3 + ST2: assistente AI in streaming)', () => {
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

  it('INVIA un messaggio e RENDER la risposta in streaming con i badge dei tool eseguiti', async () => {
    const { calls } = mockFetch(() => ({
      status: 200,
      stream: sseBody([
        { event: 'action', data: { tool: 'list_books' } },
        { event: 'token', data: { text: 'Ci sono ' } },
        { event: 'token', data: { text: '3 libri disponibili.' } },
        { event: 'done', data: { conversationId: 'conv-1', actions: ['list_books'] } }
      ])
    }))
    renderAssistant()

    fireEvent.change(screen.getByLabelText('Scrivi un messaggio…'), { target: { value: 'Quanti libri ci sono?' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))

    // la risposta cresce con gli eventi token (qui: testo finale completo)
    expect(await screen.findByText('Ci sono 3 libri disponibili.')).toBeInTheDocument()
    expect(screen.getByText('Quanti libri ci sono?')).toBeInTheDocument()
    expect(screen.getByText('Operazioni eseguite:')).toBeInTheDocument()
    expect(screen.getByText('list_books')).toBeInTheDocument()

    const call = calls.find(c => c.url === '/api/assistant/chat/stream')
    expect(call).toBeDefined()
    expect(call!.init!.method).toBe('POST')
    expect(JSON.parse(call!.init!.body as string)).toEqual({ message: 'Quanti libri ci sono?' })
  })

  it('CONTINUA la conversazione riutilizzando il conversationId dell\'evento done', async () => {
    const { calls } = mockFetch(() => ({
      status: 200,
      stream: sseBody([
        { event: 'token', data: { text: 'Fatto.' } },
        { event: 'done', data: { conversationId: 'conv-42', actions: [] } }
      ])
    }))
    renderAssistant()

    const input = screen.getByLabelText('Scrivi un messaggio…')
    fireEvent.change(input, { target: { value: 'Primo messaggio' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))
    await screen.findByText('Fatto.')

    fireEvent.change(input, { target: { value: 'Secondo messaggio' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))

    // lo streaming è asincrono: attendi la seconda chiamata
    await waitFor(() => {
      expect(calls.filter(c => c.url === '/api/assistant/chat/stream')).toHaveLength(2)
    })
    const calls2 = calls.filter(c => c.url === '/api/assistant/chat/stream')
    expect(JSON.parse(calls2[1].init!.body as string)).toEqual({
      message: 'Secondo messaggio',
      conversationId: 'conv-42'
    })
  })

  it('MOSTRA il banner "non configurato" quando l\'API risponde 503 prima dello stream (con link per gli ADMIN)', async () => {
    setSession({ token: 'tok-test', username: 'admin', role: 'ADMIN' })
    mockFetch(() => ({
      status: 503,
      body: {
        timestamp: '2026-12-01T16:00:00',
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
    // il bubble assistente vuoto viene rimosso
    expect(screen.queryByText('Ciao')).toBeInTheDocument()
  })

  it('MOSTRA un toast con l\'errore quando lo stream fallisce a metà (evento error 502)', async () => {
    mockFetch(() => ({
      status: 200,
      stream: sseBody([
        { event: 'action', data: { tool: 'list_books' } },
        { event: 'error', data: { status: 502, message: 'Errore del provider LLM (HTTP 500).' } }
      ])
    }))
    renderAssistant()

    fireEvent.change(screen.getByLabelText('Scrivi un messaggio…'), { target: { value: 'Ciao' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))

    expect(await screen.findByText('Errore')).toBeInTheDocument()
    expect(screen.getByText('Errore del provider LLM (HTTP 500).')).toBeInTheDocument()
    // il messaggio utente resta, il bubble assistente vuoto viene rimosso
    expect(screen.getByText('Ciao')).toBeInTheDocument()
  })

  it('NUOVA conversazione: azzera i messaggi e il banner', async () => {
    setSession({ token: 'tok-test', username: 'admin', role: 'ADMIN' })
    mockFetch(() => ({
      status: 503,
      body: { timestamp: '2026-12-01T16:00:00', status: 503, error: 'Service Unavailable', message: 'Nessun provider LLM configurato' }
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
