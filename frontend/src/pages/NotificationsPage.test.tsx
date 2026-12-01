import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { NotificationsPage } from './NotificationsPage'
import { renderWithProviders, page } from '../test/test-utils'

type FetchCall = { url: string; init?: RequestInit }

const advancedConfigured = {
  loanDays: 14,
  csvDelimiter: ',',
  appName: 'Amelielib',
  appTagline: 'la libreria di amelie',
  logo: null,
  agentEnabled: false,
  smtpHost: 'smtp.example.com',
  smtpPort: 587,
  smtpUsername: 'amelie',
  smtpFrom: 'amelie@example.com',
  smtpFromName: 'Amelielib',
  smtpUseTls: true
}

const templates = [
  {
    id: 'overdue',
    subject: 'Promemoria: libri in ritardo',
    body: 'Ciao {{firstName}}, hai {{loanCount}} libri in ritardo: {{overdueBooks}}.'
  },
  { id: 'generic', subject: 'Messaggio da {{appName}}', body: 'Ciao {{firstName}}!' }
]

const membersPage = page(3, [
  { id: 1, firstName: 'Mario', lastName: 'Rossi', email: 'mario@example.com', active: true },
  { id: 2, firstName: 'Anna', lastName: 'Bianchi', email: null, active: true },
  { id: 3, firstName: 'Luca', lastName: 'Verdi', email: 'luca@example.com', active: true }
])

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

function defaultHandler(url: string, init?: RequestInit): { status: number; body?: unknown } {
  if (url === '/api/admin/advanced') return { status: 200, body: advancedConfigured }
  if (url === '/api/notifications/templates') return { status: 200, body: templates }
  if (url.startsWith('/api/notifications/templates/')) return { status: 200, body: { id: 'overdue', subject: 'S', body: 'B' } }
  if (url.startsWith('/api/members?')) return { status: 200, body: membersPage }
  if (url === '/api/notifications/preview')
    return {
      status: 200,
      body: { subject: 'Promemoria: libri in ritardo', body: 'Ciao Mario, hai 2 libri in ritardo: Il nome della rosa.' }
    }
  if (url === '/api/notifications/send')
    return {
      status: 200,
      body: {
        sent: 1,
        failed: 1,
        skipped: 1,
        details: [
          { memberId: 1, email: 'mario@example.com', status: 'SENT' },
          { memberId: 2, email: null, status: 'NO_EMAIL' },
          { memberId: 3, email: 'luca@example.com', status: 'FAILED', error: 'SMTP timeout' }
        ]
      }
    }
  if (url === '/api/admin/notifications/test') return { status: 200, body: { to: 'test@example.com' } }
  return { status: 404, body: { message: 'Risorsa non trovata' } }
}

function renderNotifications() {
  renderWithProviders(
    <MemoryRouter>
      <NotificationsPage />
    </MemoryRouter>
  )
}

beforeEach(() => {
  vi.unstubAllGlobals()
})

describe('NotificationsPage (NS3: notifiche email)', () => {
  it('RENDER la pagina con SMTP configurata, template e destinatari', async () => {
    mockFetch(defaultHandler)
    renderNotifications()

    expect(await screen.findByText('Notifiche email')).toBeInTheDocument()
    expect(await screen.findByText('Configurata')).toBeInTheDocument()
    expect(screen.getByText('smtp.example.com:587 · amelie@example.com')).toBeInTheDocument()
    expect(await screen.findByDisplayValue('Promemoria: libri in ritardo')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Iscritti con prestiti in ritardo' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: 'Invia notifiche' })).toBeInTheDocument()
  })

  it('RENDER il banner "Non configurata" se manca host o mittente', async () => {
    mockFetch(url =>
      url === '/api/admin/advanced'
        ? { status: 200, body: { ...advancedConfigured, smtpHost: '', smtpFrom: '' } }
        : defaultHandler(url)
    )
    renderNotifications()

    expect(await screen.findByText('Non configurata')).toBeInTheDocument()
    expect(
      screen.getByText("Configura host e mittente in Impostazioni → Avanzate per abilitare l'invio delle email.")
    ).toBeInTheDocument()
  })

  it('RIFIUTA l\'email di prova senza destinatario (toast, nessuna chiamata API)', async () => {
    const { calls } = mockFetch(defaultHandler)
    renderNotifications()

    await screen.findByText('Configurata')
    fireEvent.click(screen.getByRole('button', { name: 'Invia email di prova' }))

    expect(await screen.findByText('Destinatario mancante')).toBeInTheDocument()
    expect(screen.getByText('Inserisci l\'indirizzo email del destinatario.')).toBeInTheDocument()
    expect(calls.some(c => c.url === '/api/admin/notifications/test')).toBe(false)
  })

  it('INVIA l\'email di prova (POST /api/admin/notifications/test) con toast di successo', async () => {
    const { calls } = mockFetch(defaultHandler)
    renderNotifications()

    await screen.findByText('Configurata')
    fireEvent.change(screen.getByLabelText('Destinatario'), { target: { value: 'test@example.com' } })
    fireEvent.click(screen.getByRole('button', { name: 'Invia email di prova' }))

    expect(await screen.findByText('Email di prova inviata')).toBeInTheDocument()
    expect(screen.getByText('Controlla la casella di test@example.com.')).toBeInTheDocument()
    const call = calls.find(c => c.url === '/api/admin/notifications/test')
    expect(call).toBeDefined()
    expect(JSON.parse(call!.init!.body as string)).toEqual({ to: 'test@example.com' })
  })

  it('SALVA il template modificato (PUT /api/notifications/templates/{id}) e rimuove il badge "non salvate"', async () => {
    const { calls } = mockFetch(defaultHandler)
    renderNotifications()

    await screen.findByDisplayValue('Promemoria: libri in ritardo')
    fireEvent.change(screen.getByLabelText('Oggetto'), {
      target: { value: 'Promemoria: libri in ritardo (urgente)' }
    })
    expect(screen.getByText('Modifiche non salvate')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Salva template' }))

    expect(await screen.findByText('Template salvato')).toBeInTheDocument()
    expect(screen.getByText('Il template Promemoria ritardati è stato aggiornato.')).toBeInTheDocument()
    expect(screen.queryByText('Modifiche non salvate')).not.toBeInTheDocument()
    const call = calls.find(c => c.url === '/api/notifications/templates/overdue')
    expect(call).toBeDefined()
    expect(JSON.parse(call!.init!.body as string)).toEqual({
      subject: 'Promemoria: libri in ritardo (urgente)',
      body: 'Ciao {{firstName}}, hai {{loanCount}} libri in ritardo: {{overdueBooks}}.'
    })
  })

  it('CAMBIA template e carica nel editor il subject/body del nuovo template', async () => {
    mockFetch(defaultHandler)
    renderNotifications()

    await screen.findByDisplayValue('Promemoria: libri in ritardo')
    fireEvent.change(screen.getByLabelText('Template'), { target: { value: 'generic' } })

    expect(await screen.findByDisplayValue('Messaggio da {{appName}}')).toBeInTheDocument()
    expect(screen.getByDisplayValue('Ciao {{firstName}}!')).toBeInTheDocument()
  })

  it('RIFIUTA l\'anteprima senza iscritto selezionato (toast)', async () => {
    mockFetch(defaultHandler)
    renderNotifications()

    await screen.findByText('Configurata')
    fireEvent.click(screen.getByRole('button', { name: 'Anteprima' }))

    expect(await screen.findByText('Iscritto mancante')).toBeInTheDocument()
    expect(screen.getByText('Seleziona un iscritto per l\'anteprima.')).toBeInTheDocument()
  })

  it('APRE l\'anteprima (POST /api/notifications/preview) con il template reso per l\'iscritto', async () => {
    const { calls } = mockFetch(defaultHandler)
    renderNotifications()

    await screen.findByText('Configurata')
    fireEvent.change(screen.getByLabelText('Iscritto di prova'), { target: { value: '1' } })
    fireEvent.click(screen.getByRole('button', { name: 'Anteprima' }))

    expect(await screen.findByRole('dialog')).toBeInTheDocument()
    expect(screen.getByText('Ciao Mario, hai 2 libri in ritardo: Il nome della rosa.')).toBeInTheDocument()
    const call = calls.find(c => c.url === '/api/notifications/preview')
    expect(call).toBeDefined()
    expect(JSON.parse(call!.init!.body as string)).toEqual({ templateId: 'overdue', memberId: 1 })
  })

  it('INVIA le notifiche OVERDUE (conferma → POST /api/notifications/send) e RENDER il riepilogo per iscritto', async () => {
    const { calls } = mockFetch(defaultHandler)
    renderNotifications()

    await screen.findByText('Configurata')
    fireEvent.click(screen.getByRole('button', { name: 'Invia notifiche' }))

    expect(await screen.findByRole('dialog')).toBeInTheDocument()
    expect(
      screen.getByText("Confermi l'invio delle notifiche email usando il template Promemoria ritardati?")
    ).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))

    expect(await screen.findByText('Invio completato')).toBeInTheDocument()
    expect(screen.getByText('1 inviate, 1 fallite, 1 saltate.')).toBeInTheDocument()
    expect(screen.getByText('Inviate: 1')).toBeInTheDocument()
    expect(screen.getByText('Fallite: 1')).toBeInTheDocument()
    expect(screen.getByText('Saltate: 1')).toBeInTheDocument()
    // I nomi compaiono sia nella tabella dei risultati sia nelle opzioni del select di anteprima
    expect(screen.getAllByText('Mario Rossi').length).toBeGreaterThanOrEqual(1)
    expect(screen.getByText('Inviata')).toBeInTheDocument()
    expect(screen.getAllByText('Anna Bianchi').length).toBeGreaterThanOrEqual(1)
    expect(screen.getByText('Senza email')).toBeInTheDocument()
    expect(screen.getAllByText('Luca Verdi').length).toBeGreaterThanOrEqual(1)
    expect(screen.getByText('Fallita')).toBeInTheDocument()
    expect(screen.getByText('SMTP timeout')).toBeInTheDocument()
    const call = calls.find(c => c.url === '/api/notifications/send')
    expect(call).toBeDefined()
    expect(JSON.parse(call!.init!.body as string)).toEqual({
      templateId: 'overdue',
      recipients: { kind: 'OVERDUE' },
      subject: 'Promemoria: libri in ritardo',
      body: 'Ciao {{firstName}}, hai {{loanCount}} libri in ritardo: {{overdueBooks}}.'
    })
  })

  it('RIFIUTA l\'invio MEMBERS senza iscritti selezionati (toast)', async () => {
    mockFetch(defaultHandler)
    renderNotifications()

    await screen.findByText('Configurata')
    fireEvent.click(screen.getByRole('button', { name: 'Iscritti specifici' }))
    await waitFor(() => expect(screen.getAllByText('Mario Rossi').length).toBeGreaterThanOrEqual(1))

    fireEvent.click(screen.getByRole('button', { name: 'Invia notifiche' }))

    expect(await screen.findByText('Nessun destinatario')).toBeInTheDocument()
    expect(screen.getByText('Seleziona almeno un iscritto.')).toBeInTheDocument()
  })

  it('INVIA le notifiche a iscritti specifici (recipients MEMBERS + memberIds) e RENDER il riepilogo', async () => {
    const { calls } = mockFetch(defaultHandler)
    renderNotifications()

    await screen.findByText('Configurata')
    fireEvent.click(screen.getByRole('button', { name: 'Iscritti specifici' }))
    await waitFor(() => expect(screen.getAllByText('Mario Rossi').length).toBeGreaterThanOrEqual(1))
    expect(screen.getByText('senza email')).toBeInTheDocument()

    // Il label contiene anche l'email: seleziona il checkbox per ruolo (primo iscritto = Mario)
    fireEvent.click(screen.getAllByRole('checkbox')[0])
    fireEvent.click(screen.getByRole('button', { name: 'Invia notifiche' }))

    expect(await screen.findByRole('dialog')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Invia' }))

    expect(await screen.findByText('Invio completato')).toBeInTheDocument()
    const call = calls.find(c => c.url === '/api/notifications/send')
    expect(call).toBeDefined()
    expect(JSON.parse(call!.init!.body as string)).toEqual({
      templateId: 'overdue',
      recipients: { kind: 'MEMBERS', memberIds: [1] },
      subject: 'Promemoria: libri in ritardo',
      body: 'Ciao {{firstName}}, hai {{loanCount}} libri in ritardo: {{overdueBooks}}.'
    })
  })
})
