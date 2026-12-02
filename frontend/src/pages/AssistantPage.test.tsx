import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { AssistantPage } from './AssistantPage'
import { renderWithProviders, page } from '../test/test-utils'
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

describe('AssistantPage (AG7: rendering markdown delle risposte)', () => {
  function sendAndAwait(reply: string) {
    mockFetch(() => ({
      status: 200,
      stream: sseBody([
        { event: 'token', data: { text: reply } },
        { event: 'done', data: { conversationId: 'conv-md', actions: [] } }
      ])
    }))
    renderAssistant()
    fireEvent.change(screen.getByLabelText('Scrivi un messaggio…'), { target: { value: 'Domanda' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))
  }

  it('RENDER una tabella markdown come tabella con header e celle', async () => {
    sendAndAwait('| Titolo | Autore |\n|---|---|\n| Dune | Frank Herbert |')

    const table = await screen.findByRole('table')
    expect(table).toBeInTheDocument()
    expect(screen.getByRole('columnheader', { name: 'Titolo' })).toBeInTheDocument()
    expect(screen.getByRole('columnheader', { name: 'Autore' })).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: 'Dune' })).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: 'Frank Herbert' })).toBeInTheDocument()
  })

  it('RENDER un blocco di codice in monospace dentro un <pre>', async () => {
    sendAndAwait('Ecco il comando:\n\n```bash\nmvn test\n```')

    const code = await screen.findByText('mvn test')
    expect(code.closest('pre')).not.toBeNull()
    expect(code).toHaveClass('font-mono')
  })

  it('RENDER il testo semplice invariato (senza markdown)', async () => {
    sendAndAwait('Ci sono 3 libri disponibili.')

    expect(await screen.findByText('Ci sono 3 libri disponibili.')).toBeInTheDocument()
  })

  it('RENDER gli emoji come testo (senza immagini)', async () => {
    sendAndAwait('✅ Fatto! 📚')

    expect(await screen.findByText('✅ Fatto! 📚')).toBeInTheDocument()
  })

  it('NON RENDER l\'HTML grezzo nelle risposte (nessun XSS)', async () => {
    sendAndAwait("Ciao <b>mondo</b> <script>alert('x')</script>")

    // l'HTML appare come testo letterale, non come elementi
    expect(await screen.findByText(/<b>mondo<\/b>/)).toBeInTheDocument()
    expect(document.querySelector('b')).toBeNull()
    expect(document.querySelector('script')).toBeNull()
  })
})

describe('AssistantPage (AG6 TAG6.3: cronologia conversazioni)', () => {
  const CONV1 = {
    id: 'conv-1',
    title: 'Quanti libri ci sono?',
    createdAt: '2026-12-01T10:00:00',
    updatedAt: '2026-12-01T10:05:00'
  }
  const CONV2 = {
    id: 'conv-2',
    title: 'Prestiti in scadenza',
    createdAt: '2026-12-02T09:00:00',
    updatedAt: '2026-12-02T09:01:00'
  }

  /** Mock API conversazioni: lista, dettaglio, delete (stato mutabile) + stream. */
  function mockConversations() {
    const items = [CONV1, CONV2]
    const messages: Record<string, Array<{ role: string; content: string }>> = {
      'conv-2': [
        { role: 'user', content: 'Ci sono prestiti in scadenza?' },
        { role: 'assistant', content: 'Sì, 2 prestiti sono in scadenza.' }
      ]
    }
    const calls: FetchCall[] = []
    const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
      calls.push({ url, init })
      if (url === '/api/assistant/conversations?page=0&size=50') {
        return { ok: true, status: 200, json: async () => page(items.length, [...items], 50) } as unknown as Response
      }
      const m = url.match(/^\/api\/assistant\/conversations\/([^/]+)$/)
      if (m) {
        const id = m[1]
        if (init?.method === 'DELETE') {
          const i = items.findIndex(c => c.id === id)
          if (i >= 0) items.splice(i, 1)
          return { ok: true, status: 204, json: async () => undefined } as unknown as Response
        }
        const c = items.find(x => x.id === id)
        if (!c) return { ok: false, status: 404, json: async () => ({ message: 'Risorsa non trovata' }) } as unknown as Response
        return { ok: true, status: 200, json: async () => ({ ...c, messages: messages[id] ?? [] }) } as unknown as Response
      }
      if (url === '/api/assistant/chat/stream') {
        return {
          ok: true,
          status: 200,
          body: sseBody([
            { event: 'token', data: { text: 'RISPOSTA' } },
            { event: 'done', data: { conversationId: 'conv-2', actions: [] } }
          ])
        } as unknown as Response
      }
      return { ok: true, status: 200, json: async () => ({}) } as unknown as Response
    })
    vi.stubGlobal('fetch', fetchMock)
    return { calls }
  }

  it('RENDER la cronologia con titolo e data di ogni conversazione', async () => {
    mockConversations()
    renderAssistant()

    expect(await screen.findByText('Quanti libri ci sono?')).toBeInTheDocument()
    expect(screen.getByText('Prestiti in scadenza')).toBeInTheDocument()
    // date formattate nella locale UI (it: gg/mm/aaaa)
    expect(screen.getByText('01/12/2026')).toBeInTheDocument()
    expect(screen.getByText('02/12/2026')).toBeInTheDocument()
  })

  it('RIPRENDE una conversazione: carica i messaggi e usa il suo conversationId nel prossimo invio', async () => {
    const { calls } = mockConversations()
    renderAssistant()

    fireEvent.click(await screen.findByText('Prestiti in scadenza'))

    expect(await screen.findByText('Sì, 2 prestiti sono in scadenza.')).toBeInTheDocument()
    expect(screen.getByText('Ci sono prestiti in scadenza?')).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText('Scrivi un messaggio…'), { target: { value: 'Grazie' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))
    expect(await screen.findByText('RISPOSTA')).toBeInTheDocument()

    const call = calls.find(c => c.url === '/api/assistant/chat/stream')
    expect(JSON.parse(call!.init!.body as string)).toEqual({ message: 'Grazie', conversationId: 'conv-2' })
  })

  it('ELIMINA una conversazione dopo la conferma: DELETE 204 e scompare dalla cronologia', async () => {
    const { calls } = mockConversations()
    renderAssistant()
    await screen.findByText('Prestiti in scadenza')

    // un tasto cestino per conversazione: il secondo è quello di conv-2
    fireEvent.click(screen.getAllByRole('button', { name: 'Elimina conversazione' })[1])
    expect(await screen.findByRole('dialog')).toBeInTheDocument()
    expect(
      screen.getByText("Vuoi eliminare la conversazione «Prestiti in scadenza»? L'operazione non può essere annullata.")
    ).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Elimina' }))

    await waitFor(() => {
      expect(calls.some(c => c.init?.method === 'DELETE' && c.url === '/api/assistant/conversations/conv-2')).toBe(true)
    })
    // dopo l'invalidazione la lista viene ricaricata: la conversazione scompare
    await waitFor(() => {
      expect(screen.queryByText('Prestiti in scadenza')).not.toBeInTheDocument()
    })
  })
})

describe('AssistantPage (UX5: cronologia mobile + bottone "Nuova conversazione")', () => {
  const CONV1 = {
    id: 'conv-1',
    title: 'Quanti libri ci sono?',
    createdAt: '2026-12-01T10:00:00',
    updatedAt: '2026-12-01T10:05:00'
  }
  const CONV2 = {
    id: 'conv-2',
    title: 'Prestiti in scadenza',
    createdAt: '2026-12-02T09:00:00',
    updatedAt: '2026-12-02T09:01:00'
  }

  /** Mock API conversazioni: lista, dettaglio, delete (stato mutabile) + stream. */
  function mockConversations() {
    const items = [CONV1, CONV2]
    const messages: Record<string, Array<{ role: string; content: string }>> = {
      'conv-2': [
        { role: 'user', content: 'Ci sono prestiti in scadenza?' },
        { role: 'assistant', content: 'Sì, 2 prestiti sono in scadenza.' }
      ]
    }
    const calls: FetchCall[] = []
    const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
      calls.push({ url, init })
      if (url === '/api/assistant/conversations?page=0&size=50') {
        return { ok: true, status: 200, json: async () => page(items.length, [...items], 50) } as unknown as Response
      }
      const m = url.match(/^\/api\/assistant\/conversations\/([^/]+)$/)
      if (m) {
        const id = m[1]
        if (init?.method === 'DELETE') {
          const i = items.findIndex(c => c.id === id)
          if (i >= 0) items.splice(i, 1)
          return { ok: true, status: 204, json: async () => undefined } as unknown as Response
        }
        const c = items.find(x => x.id === id)
        if (!c) return { ok: false, status: 404, json: async () => ({ message: 'Risorsa non trovata' }) } as unknown as Response
        return { ok: true, status: 200, json: async () => ({ ...c, messages: messages[id] ?? [] }) } as unknown as Response
      }
      if (url === '/api/assistant/chat/stream') {
        return {
          ok: true,
          status: 200,
          body: sseBody([
            { event: 'token', data: { text: 'RISPOSTA' } },
            { event: 'done', data: { conversationId: 'conv-2', actions: [] } }
          ])
        } as unknown as Response
      }
      return { ok: true, status: 200, json: async () => ({}) } as unknown as Response
    })
    vi.stubGlobal('fetch', fetchMock)
    return { calls }
  }

  it('TAG5.1: APRE e CHIUDE il pannello cronologia mobile con il toggle', async () => {
    mockConversations()
    renderAssistant()
    await screen.findByText('Prestiti in scadenza')

    const toggle = screen.getByRole('button', { name: 'Cronologia conversazioni' })
    expect(toggle).toHaveAttribute('aria-expanded', 'false')

    fireEvent.click(toggle)
    const panel = await screen.findByRole('dialog', { name: 'Conversazioni' })
    expect(toggle).toHaveAttribute('aria-expanded', 'true')
    // lista riusata: titolo + data di ogni conversazione
    expect(within(panel).getByText('Quanti libri ci sono?')).toBeInTheDocument()
    expect(within(panel).getByText('Prestiti in scadenza')).toBeInTheDocument()
    expect(within(panel).getByText('01/12/2026')).toBeInTheDocument()
    expect(within(panel).getByText('02/12/2026')).toBeInTheDocument()

    // chiusura con il bottone Chiudi
    fireEvent.click(within(panel).getByRole('button', { name: 'Chiudi' }))
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Conversazioni' })).not.toBeInTheDocument())
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
  })

  it('TAG5.1: CHIUDE il pannello cronologia mobile con ESC', async () => {
    mockConversations()
    renderAssistant()
    await screen.findByText('Prestiti in scadenza')

    fireEvent.click(screen.getByRole('button', { name: 'Cronologia conversazioni' }))
    await screen.findByRole('dialog', { name: 'Conversazioni' })

    fireEvent.keyDown(document, { key: 'Escape' })
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Conversazioni' })).not.toBeInTheDocument())
  })

  it('TAG5.1: RIPRENDE una conversazione dal pannello mobile e lo chiude', async () => {
    const { calls } = mockConversations()
    renderAssistant()
    await screen.findByText('Prestiti in scadenza')

    fireEvent.click(screen.getByRole('button', { name: 'Cronologia conversazioni' }))
    const panel = await screen.findByRole('dialog', { name: 'Conversazioni' })
    fireEvent.click(within(panel).getByText('Prestiti in scadenza'))

    // i messaggi vengono caricati e il pannello si chiude
    expect(await screen.findByText('Sì, 2 prestiti sono in scadenza.')).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Conversazioni' })).not.toBeInTheDocument())

    fireEvent.change(screen.getByLabelText('Scrivi un messaggio…'), { target: { value: 'Grazie' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))
    expect(await screen.findByText('RISPOSTA')).toBeInTheDocument()

    const call = calls.find(c => c.url === '/api/assistant/chat/stream')
    expect(JSON.parse(call!.init!.body as string)).toEqual({ message: 'Grazie', conversationId: 'conv-2' })
  })

  it('TAG5.1: ELIMINA una conversazione dal pannello mobile con conferma', async () => {
    const { calls } = mockConversations()
    renderAssistant()
    await screen.findByText('Prestiti in scadenza')

    fireEvent.click(screen.getByRole('button', { name: 'Cronologia conversazioni' }))
    const panel = await screen.findByRole('dialog', { name: 'Conversazioni' })
    // un tasto cestino per conversazione: il secondo è quello di conv-2
    fireEvent.click(within(panel).getAllByRole('button', { name: 'Elimina conversazione' })[1])

    // il dialogo di conferma si apre sopra il pannello
    expect(
      await screen.findByText("Vuoi eliminare la conversazione «Prestiti in scadenza»? L'operazione non può essere annullata.")
    ).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Elimina' }))

    await waitFor(() => {
      expect(calls.some(c => c.init?.method === 'DELETE' && c.url === '/api/assistant/conversations/conv-2')).toBe(true)
    })
    await waitFor(() => {
      expect(screen.queryByText('Prestiti in scadenza')).not.toBeInTheDocument()
    })
  })

  it('TAG5.2: RENDER il bottone "Nuova conversazione" con la variante outline', () => {
    mockConversations()
    renderAssistant()
    const btn = screen.getByRole('button', { name: 'Nuova conversazione' })
    expect(btn).toHaveClass('border')
    expect(btn).toHaveClass('border-line-strong')
  })
})
