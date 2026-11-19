import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MembersPage } from './MembersPage'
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

const members = [
  {
    id: 1, firstName: 'Maria', lastName: 'Rossi', email: 'm.rossi@esempio.it',
    street: 'Via Roma 1', zipCode: '00100', city: 'Roma', province: 'RM',
    registrationDate: '2025-12-01', active: true
  },
  { id: 4, firstName: 'Marco', lastName: 'Conti', email: 'm.conti@esempio.it', registrationDate: '2025-07-21', active: false }
]

function membersHandler(overrides?: (url: string, init?: RequestInit) => { status: number; body?: unknown } | undefined) {
  return (url: string, init?: RequestInit) => {
    if (overrides) {
      const r = overrides(url, init)
      if (r) return r
    }
    if (url.startsWith('/api/members?')) return { status: 200, body: page(2, members) }
    return { status: 404, body: { message: 'Risorsa non trovata' } }
  }
}

beforeEach(() => {
  vi.unstubAllGlobals()
})

describe('MembersPage', () => {
  it('RENDER la tabella iscritti con badge attivo/inattivo', async () => {
    mockFetch(membersHandler())
    renderWithProviders(<MembersPage />)

    expect(await screen.findByText('Maria Rossi')).toBeInTheDocument()
    expect(screen.getByText('m.rossi@esempio.it')).toBeInTheDocument()
    // S48: colonna indirizzo con il display composto
    expect(screen.getByText('Via Roma 1, 00100 Roma (RM)')).toBeInTheDocument()
    expect(screen.getByText('Attivo')).toBeInTheDocument()
    expect(screen.getByText('Inattivo')).toBeInTheDocument()
    // AM10: toolbar export/import CSV
    expect(screen.getByRole('button', { name: 'Esporta CSV' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Importa CSV' })).toBeInTheDocument()
  })

  it('FILTRA per attivi (parametro active=true)', async () => {
    const { calls } = mockFetch(membersHandler())
    renderWithProviders(<MembersPage />)

    fireEvent.change(await screen.findByLabelText('Filtra per stato'), { target: { value: 'true' } })
    await waitFor(() => {
      expect(calls.some(c => c.url.includes('active=true'))).toBe(true)
    })
  })

  it('REGISTRA un nuovo iscritto (POST /api/members)', async () => {
    const created = { ...members[0], id: 7 }
    const { calls } = mockFetch(
      membersHandler((url, init) =>
        url === '/api/members' && init?.method === 'POST' ? { status: 201, body: created } : undefined
      )
    )
    renderWithProviders(<MembersPage />)

    fireEvent.click(await screen.findByText('Nuovo iscritto'))
    const dialog = await screen.findByRole('dialog')
    const inputs = dialog.querySelectorAll('input')
    fireEvent.change(inputs[0]!, { target: { value: 'Anna' } })
    fireEvent.change(inputs[1]!, { target: { value: 'Neri' } })
    fireEvent.change(inputs[2]!, { target: { value: 'a.neri@esempio.it' } })
    fireEvent.click(screen.getByText('Registra'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/members' && c.init?.method === 'POST')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'POST')!.init!.body as string)
    expect(body).toMatchObject({ firstName: 'Anna', lastName: 'Neri', email: 'a.neri@esempio.it' })
    expect(await screen.findByText('Iscritto registrato')).toBeInTheDocument()
  })

  it('REGISTRA un iscritto con indirizzo (POST include i campi indirizzo, S48)', async () => {
    const created = { ...members[0], id: 8, street: 'Via Torino 5', zipCode: '10100', city: 'Torino', province: 'TO' }
    const { calls } = mockFetch(
      membersHandler((url, init) =>
        url === '/api/members' && init?.method === 'POST' ? { status: 201, body: created } : undefined
      )
    )
    renderWithProviders(<MembersPage />)

    fireEvent.click(await screen.findByText('Nuovo iscritto'))
    const dialog = await screen.findByRole('dialog')
    const inputs = dialog.querySelectorAll('input')
    // 0 nome, 1 cognome, 2 email, 3 telefono, 4 via, 5 CAP, 6 città, 7 provincia
    fireEvent.change(inputs[0]!, { target: { value: 'Anna' } })
    fireEvent.change(inputs[1]!, { target: { value: 'Neri' } })
    fireEvent.change(inputs[2]!, { target: { value: 'a.neri@esempio.it' } })
    fireEvent.change(inputs[3]!, { target: { value: '+39 333' } })
    fireEvent.change(inputs[4]!, { target: { value: 'Via Torino 5' } })
    fireEvent.change(inputs[5]!, { target: { value: '10100' } })
    fireEvent.change(inputs[6]!, { target: { value: 'Torino' } })
    fireEvent.change(inputs[7]!, { target: { value: 'TO' } })
    fireEvent.click(screen.getByText('Registra'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/members' && c.init?.method === 'POST')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'POST')!.init!.body as string)
    expect(body).toMatchObject({
      firstName: 'Anna', lastName: 'Neri', email: 'a.neri@esempio.it',
      phone: '+39 333', street: 'Via Torino 5', zipCode: '10100', city: 'Torino', province: 'TO',
      active: true
    })
    expect(await screen.findByText('Iscritto registrato')).toBeInTheDocument()
  })

  it('MODIFICA lo stato attivo di un iscritto (PUT active=false, S48)', async () => {
    const updated = { ...members[0], active: false }
    const { calls } = mockFetch(
      membersHandler((url, init) =>
        url === '/api/members/1' && init?.method === 'PUT' ? { status: 200, body: updated } : undefined
      )
    )
    renderWithProviders(<MembersPage />)

    const editButtons = await screen.findAllByTitle('Modifica')
    fireEvent.click(editButtons[0]!) // la riga dell'iscritto con ID 1
    const dialog = await screen.findByRole('dialog')
    const statusSelect = dialog.querySelector('select')!
    fireEvent.change(statusSelect, { target: { value: 'false' } })
    fireEvent.click(screen.getByText('Salva'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/members/1' && c.init?.method === 'PUT')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'PUT')!.init!.body as string)
    expect(body.active).toBe(false)
    expect(body.street).toBe('Via Roma 1') // precompilato dall'iscritto esistente
    expect(await screen.findByText('Iscritto aggiornato')).toBeInTheDocument()
  })

  it('RIFIUTA un email non valida (validazione client)', async () => {
    const { calls } = mockFetch(membersHandler())
    renderWithProviders(<MembersPage />)

    fireEvent.click(await screen.findByText('Nuovo iscritto'))
    const dialog = await screen.findByRole('dialog')
    const inputs = dialog.querySelectorAll('input')
    fireEvent.change(inputs[0]!, { target: { value: 'Anna' } })
    fireEvent.change(inputs[1]!, { target: { value: 'Neri' } })
    fireEvent.change(inputs[2]!, { target: { value: 'non-è-una-email' } })
    fireEvent.click(screen.getByText('Registra'))

    expect(await screen.findByText('Email non valida')).toBeInTheDocument()
    expect(calls.some(c => c.init?.method === 'POST')).toBe(false)
  })

  it('GESTISCE il 400 sul delete (prestiti associati) con toast', async () => {
    mockFetch(
      membersHandler((url, init) =>
        url === '/api/members/1' && init?.method === 'DELETE'
          ? { status: 400, body: { message: 'Impossibile eliminare l' + "'iscritto con ID 1: ha prestiti associati." } }
          : undefined
      )
    )
    renderWithProviders(<MembersPage />)

    const trashButtons = await screen.findAllByTitle('Elimina')
    fireEvent.click(trashButtons[0]!)
    await screen.findByText("Eliminare l'iscritto?")
    fireEvent.click(screen.getByText('Elimina'))

    expect(await screen.findByText('Impossibile eliminare')).toBeInTheDocument()
    expect(
      screen.getByText('Impossibile eliminare l' + "'iscritto con ID 1: ha prestiti associati.")
    ).toBeInTheDocument()
  })
})
