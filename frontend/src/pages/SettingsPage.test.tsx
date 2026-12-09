import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { SettingsPage } from './SettingsPage'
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

const users = [
  { id: 1, username: 'admin', role: 'ADMIN', active: true, createdAt: '2026-11-16T10:30:00' },
  { id: 2, username: 'maria', role: 'OPERATOR', active: false, createdAt: '2026-11-15T09:00:00' }
]

function usersHandler(
  overrides?: (url: string, init?: RequestInit) => { status: number; body?: unknown } | undefined
) {
  return (url: string, init?: RequestInit) => {
    if (overrides) {
      const r = overrides(url, init)
      if (r) return r
    }
    if (url.startsWith('/api/admin/users?')) return { status: 200, body: page(2, users) }
    return { status: 404, body: { message: 'Risorsa non trovata' } }
  }
}

function renderSettings() {
  renderWithProviders(
    <MemoryRouter>
      <SettingsPage />
    </MemoryRouter>
  )
}

beforeEach(() => {
  vi.unstubAllGlobals()
})

describe('SettingsPage (AM4, tab Utenti)', () => {
  it('RENDER la tabella utenti con badge ruolo/stato e data di creazione', async () => {
    mockFetch(usersHandler())
    renderSettings()

    expect(await screen.findByText('admin')).toBeInTheDocument()
    expect(screen.getByText('maria')).toBeInTheDocument()
    expect(screen.getByText('Administrator')).toBeInTheDocument()
    expect(screen.getByText('Operator')).toBeInTheDocument()
    expect(screen.getByText('Attivo')).toBeInTheDocument()
    expect(screen.getByText('Inattivo')).toBeInTheDocument()
    expect(screen.getByText('16/11/2026')).toBeInTheDocument()
  })

  it('FILTRA per username (parametro q, debounce 300 ms)', async () => {
    const { calls } = mockFetch(usersHandler())
    renderSettings()

    fireEvent.change(await screen.findByLabelText('Cerca per username'), { target: { value: 'ann' } })
    await waitFor(
      () => {
        expect(calls.some(c => c.url.includes('q=ann'))).toBe(true)
      },
      { timeout: 2000 }
    )
  })

  it('CREA un nuovo utente (POST /api/admin/users)', async () => {
    const created = { id: 3, username: 'luca', role: 'ADMIN', active: true, createdAt: '2026-11-17T12:00:00' }
    const { calls } = mockFetch(
      usersHandler((url, init) =>
        url === '/api/admin/users' && init?.method === 'POST' ? { status: 201, body: created } : undefined
      )
    )
    renderSettings()

    fireEvent.click(await screen.findByText('Nuovo utente'))
    const dialog = await screen.findByRole('dialog')
    const inputs = dialog.querySelectorAll('input')
    fireEvent.change(inputs[0]!, { target: { value: 'luca' } })
    fireEvent.change(inputs[1]!, { target: { value: 'pw-123' } })
    fireEvent.change(dialog.querySelector('select')!, { target: { value: 'ADMIN' } })
    fireEvent.click(screen.getByText('Crea'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/admin/users' && c.init?.method === 'POST')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'POST')!.init!.body as string)
    expect(body).toMatchObject({ username: 'luca', password: 'pw-123', role: 'ADMIN' })
    expect(await screen.findByText('Utente creato')).toBeInTheDocument()
  })

  it('AGGIORNA un utente (PUT /api/admin/users/{id}, senza password se non inserito)', async () => {
    const updated = { id: 2, username: 'maria', role: 'ADMIN', active: true, createdAt: '2026-11-15T09:00:00' }
    const { calls } = mockFetch(
      usersHandler((url, init) =>
        url === '/api/admin/users/2' && init?.method === 'PUT' ? { status: 200, body: updated } : undefined
      )
    )
    renderSettings()

    const editButtons = await screen.findAllByTitle('Modifica')
    fireEvent.click(editButtons[1]!) // la riga di maria (id 2, OPERATOR, inattivo)
    const dialog = await screen.findByRole('dialog')
    fireEvent.change(dialog.querySelector('select')!, { target: { value: 'ADMIN' } })
    const checkbox = dialog.querySelector('input[type=checkbox]')!
    fireEvent.click(checkbox)
    fireEvent.click(screen.getByText('Salva'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/admin/users/2' && c.init?.method === 'PUT')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'PUT')!.init!.body as string)
    expect(body).toEqual({ role: 'ADMIN', active: true })
    expect(await screen.findByText('Utente aggiornato')).toBeInTheDocument()
  })

  it('GESTISCE il 400 sul delete (ultimo Administrator) con toast', async () => {
    mockFetch(
      usersHandler((url, init) =>
        url === '/api/admin/users/1' && init?.method === 'DELETE'
          ? { status: 400, body: { message: "L'ultimo Administrator non può essere eliminato." } }
          : undefined
      )
    )
    renderSettings()

    const trashButtons = await screen.findAllByTitle('Elimina')
    fireEvent.click(trashButtons[0]!)
    await screen.findByText('Eliminare l\'utente?')
    fireEvent.click(screen.getByText('Elimina'))

    expect(await screen.findByText('Impossibile eliminare')).toBeInTheDocument()
    expect(await screen.findByText("L'ultimo Administrator non può essere eliminato.")).toBeInTheDocument()
  })

  it('MOSTRA il toast 403 se il ruolo non è più Administrator', async () => {
    mockFetch(
      () => ({ status: 403, body: { message: 'Ruolo insufficiente: richiede Administrator' } })
    )
    renderSettings()

    expect(await screen.findByText('Accesso non autorizzato')).toBeInTheDocument()
    expect(screen.getByText('Questa sezione è riservata agli Administrator.')).toBeInTheDocument()
  })
})

function settingsHandler(
  overrides?: (url: string, init?: RequestInit) => { status: number; body?: unknown } | undefined
) {
  return (url: string, init?: RequestInit) => {
    if (overrides) {
      const r = overrides(url, init)
      if (r) return r
    }
    if (url === '/api/admin/settings' && init?.method !== 'PUT') {
      return { status: 200, body: { dbType: 'h2', jdbcUrl: 'jdbc:h2:file:./data/librarydb' } }
    }
    if (url === '/api/admin/settings' && init?.method === 'PUT') {
      return {
        status: 200,
        body: {
          dbType: 'postgres',
          host: 'db.lab',
          port: 5432,
          name: 'lib',
          username: 'u1',
          password: '••••••',
          jdbcUrl: 'jdbc:postgresql://db.lab:5432/lib'
        }
      }
    }
    if (url === '/api/admin/advanced') {
      return { status: 200, body: { loanDays: 14 } }
    }
    return { status: 404, body: { message: 'Risorsa non trovata' } }
  }
}

describe('SettingsPage (AM4, TAM4.3: tab Database e Avanzate)', () => {
  it('RENDER la tab Database con l\'engine e l\'URL JDBC correnti (GET /api/admin/settings)', async () => {
    mockFetch(settingsHandler())
    renderSettings()

    fireEvent.click(await screen.findByText('Database'))

    // il select mostra l'engine salvato (h2) e l'URL JDBC di default è visibile
    const select = await screen.findByRole('combobox')
    await waitFor(() => expect(select).toHaveValue('h2'))
    expect(screen.getByText('jdbc:h2:file:./data/librarydb')).toBeInTheDocument()
  })

  it('SALVA una configurazione postgres (PUT /api/admin/settings, password invariata se non inserita)', async () => {
    const { calls } = mockFetch(settingsHandler())
    renderSettings()

    fireEvent.click(await screen.findByText('Database'))
    fireEvent.change(await screen.findByRole('combobox'), { target: { value: 'postgres' } })
    fireEvent.change(screen.getByLabelText('Host'), { target: { value: 'db.lab' } })
    fireEvent.change(screen.getByLabelText('Porta'), { target: { value: '5432' } })
    fireEvent.change(screen.getByLabelText('Nome database'), { target: { value: 'lib' } })
    fireEvent.change(screen.getByLabelText('Username'), { target: { value: 'u1' } })
    fireEvent.click(screen.getByText('Salva'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/admin/settings' && c.init?.method === 'PUT')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'PUT')!.init!.body as string)
    expect(body).toEqual({ dbType: 'postgres', host: 'db.lab', port: 5432, name: 'lib', username: 'u1' })
    expect(await screen.findByText('Configurazione salvata')).toBeInTheDocument()
  })

  it('SALVA la durata predefinita del prestito (PUT /api/admin/advanced)', async () => {
    const { calls } = mockFetch(settingsHandler())
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))
    const input = (await screen.findByLabelText('Durata predefinita del prestito (giorni)')) as HTMLInputElement
    await waitFor(() => expect(input.value).toBe('14'))
    fireEvent.change(input, { target: { value: '21' } })
    fireEvent.click(screen.getByText('Salva'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/admin/advanced' && c.init?.method === 'PUT')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'PUT')!.init!.body as string)
    // AM13/AG2: il body include anche nome/slogan (i default mostrati nei campi)
    // e il toggle agent (agentEnabled, sempre inviato)
    // NS1: + smtpPort (default 587) e smtpUseTls (sempre inviati)
    // OPS4: + overdueRemindersEnabled (sempre inviato) e overdueRemindersEveryDays (default 7)
    expect(body).toEqual({
      loanDays: 21,
      csvDelimiter: ',',
      appName: 'Amelielib',
      appTagline: 'la libreria di amelie',
      agentEnabled: false,
      smtpPort: 587,
      smtpUseTls: true,
      overdueRemindersEnabled: false,
      overdueRemindersEveryDays: 7
    })
    expect(await screen.findByText('Impostazioni avanzate aggiornate')).toBeInTheDocument()
  })

  it('RENDER il separatore CSV corrente nella tab Avanzate (AM12)', async () => {
    mockFetch(settingsHandler((url, init) => {
      if (url === '/api/admin/advanced' && init?.method !== 'PUT') {
        return { status: 200, body: { loanDays: 14, csvDelimiter: ';' } }
      }
      return undefined
    }))
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))

    const select = (await screen.findByLabelText('Separatore colonne CSV')) as HTMLSelectElement
    expect(select).toHaveValue(';')
    expect(screen.getByText('Virgola ( , )')).toBeInTheDocument()
  })

  it('UX2 (rev.): il pulsante Swagger APRE la documentazione API in una nuova scheda, non in un iframe', async () => {
    mockFetch(settingsHandler())
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))

    // la sezione è presente con il pulsante per aprire la documentazione
    expect(await screen.findByText('Documentazione API')).toBeInTheDocument()
    expect(document.querySelector('iframe')).toBeNull()

    // il click apre /swagger-ui.html in una nuova scheda (no iframe nel DOM)
    const openSpy = vi.spyOn(window, 'open').mockImplementation(() => null)
    fireEvent.click(screen.getByText('Apri Swagger'))
    expect(openSpy).toHaveBeenCalledWith('/swagger-ui.html', '_blank', 'noopener')
    expect(document.querySelector('iframe')).toBeNull()
    openSpy.mockRestore()
  })

  it('SALVA il separatore CSV cambiato (PUT /api/admin/advanced con csvDelimiter, AM12)', async () => {
    const { calls } = mockFetch(settingsHandler())
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))
    const select = (await screen.findByLabelText('Separatore colonne CSV')) as HTMLSelectElement
    await waitFor(() => expect(select).toHaveValue(','))
    fireEvent.change(select, { target: { value: ';' } })
    fireEvent.click(screen.getByText('Salva'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/admin/advanced' && c.init?.method === 'PUT')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'PUT')!.init!.body as string)
    // NS1: + smtpPort (default 587) e smtpUseTls (sempre inviati)
    // OPS4: + overdueRemindersEnabled (sempre inviato) e overdueRemindersEveryDays (default 7)
    expect(body).toEqual({
      loanDays: 14,
      csvDelimiter: ';',
      appName: 'Amelielib',
      appTagline: 'la libreria di amelie',
      agentEnabled: false,
      smtpPort: 587,
      smtpUseTls: true,
      overdueRemindersEnabled: false,
      overdueRemindersEveryDays: 7
    })
    expect(await screen.findByText('Impostazioni avanzate aggiornate')).toBeInTheDocument()
  })

  it('RENDER la tab Avanzate in sezioni container con il Salva unico in basso (UX)', async () => {
    mockFetch(settingsHandler())
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))

    // le due sezioni sono intitolate e distinguibili
    expect(await screen.findByText('Prestiti e CSV')).toBeInTheDocument()
    expect(screen.getByText('Identità dell\'app')).toBeInTheDocument()
    // un solo tasto Salva, comune a tutte le sezioni
    const saveButtons = screen.getAllByText('Salva')
    expect(saveButtons).toHaveLength(1)
  })
})

/** AM13/AG2: handler per la tab Avanzate con identità app (nome/slogan/logo)
    e toggle agent (agentEnabled). */
function advancedHandler(
  brand?: { appName?: string; appTagline?: string; logo?: string | null; agentEnabled?: boolean }
) {
  return (url: string, init?: RequestInit) => {
    if (url === '/api/admin/advanced' && init?.method !== 'PUT') {
      return {
        status: 200,
        body: {
          loanDays: 14,
          csvDelimiter: ',',
          appName: brand?.appName ?? 'Amelielib',
          appTagline: brand?.appTagline ?? 'la libreria di amelie',
          logo: brand?.logo ?? null,
          agentEnabled: brand?.agentEnabled ?? false
        }
      }
    }
    if (url === '/api/admin/advanced' && init?.method === 'PUT') {
      return { status: 200, body: JSON.parse(init.body as string) }
    }
    if (url === '/api/admin/advanced/logo' && init?.method === 'DELETE') {
      return { status: 204 }
    }
    return undefined
  }
}

/** Stub FileReader deterministico (stesso pattern del test avatar AV1). */
function stubFileReader(result: string) {
  vi.stubGlobal(
    'FileReader',
    class {
      onload: (() => void) | null = null
      result: unknown = result
      readAsDataURL = vi.fn(() => setTimeout(() => this.onload?.(), 0))
    }
  )
}

describe('SettingsPage (AM13: tab Avanzate — identità app)', () => {
  it('RENDER i campi nome/slogan e il selettore logo PNG (senza logo configurato)', async () => {
    mockFetch(settingsHandler(advancedHandler()))
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))

    const name = (await screen.findByLabelText('Nome app')) as HTMLInputElement
    const tagline = screen.getByLabelText('Slogan') as HTMLInputElement
    expect(name.value).toBe('Amelielib')
    expect(tagline.value).toBe('la libreria di amelie')
    expect(screen.getByText('Scegli PNG')).toBeInTheDocument()
    expect(screen.queryByText('Rimuovi logo')).not.toBeInTheDocument()
  })

  it('SALVA nome e slogan configurati (PUT /api/admin/advanced con appName/appTagline)', async () => {
    const { calls } = mockFetch(settingsHandler(advancedHandler()))
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))
    fireEvent.change(await screen.findByLabelText('Nome app'), { target: { value: 'Biblioteca Amalia' } })
    fireEvent.change(screen.getByLabelText('Slogan'), { target: { value: 'il mio catalogo' } })
    fireEvent.click(screen.getByText('Salva'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/admin/advanced' && c.init?.method === 'PUT')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'PUT')!.init!.body as string)
    expect(body.appName).toBe('Biblioteca Amalia')
    expect(body.appTagline).toBe('il mio catalogo')
    expect(await screen.findByText('Impostazioni avanzate aggiornate')).toBeInTheDocument()
  })

  it('SALVA un logo PNG (upload → data URL nel PUT /api/admin/advanced)', async () => {
    stubFileReader('data:image/png;base64,AAAABBBB')
    const { calls } = mockFetch(settingsHandler(advancedHandler()))
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))
    // l'input file è nascosto (display:none) → include gli elementi hidden
    const input = (await screen.findByLabelText('Scegli PNG', { ignore: 'none' })) as HTMLInputElement
    const file = new File([new Uint8Array([1, 2, 3])], 'logo.png', { type: 'image/png' })
    fireEvent.change(input, { target: { files: [file] } })

    // aspetta il fire dell'onload del FileReader stubbato (data URL in state)
    await new Promise(resolve => setTimeout(resolve, 10))
    fireEvent.click(screen.getByText('Salva'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/admin/advanced' && c.init?.method === 'PUT')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'PUT')!.init!.body as string)
    expect(body.logo).toBe('data:image/png;base64,AAAABBBB')
  })

  it('RIFIUTA un file che non è PNG (toast di errore, nessun upload)', async () => {
    mockFetch(settingsHandler(advancedHandler()))
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))
    // l'input file è nascosto (display:none) → include gli elementi hidden
    const input = (await screen.findByLabelText('Scegli PNG', { ignore: 'none' })) as HTMLInputElement
    const file = new File([new Uint8Array([1, 2, 3])], 'logo.jpg', { type: 'image/jpeg' })
    fireEvent.change(input, { target: { files: [file] } })

    expect(await screen.findByText('Logo non valido: immagine PNG richiesta, massimo 256 KB')).toBeInTheDocument()
  })

  it('RIMUOVE un logo configurato (DELETE /api/admin/advanced/logo, toast di successo)', async () => {
    const logo = 'data:image/png;base64,AAAABBBB'
    mockFetch(settingsHandler(advancedHandler({ appName: 'Biblioteca', appTagline: 'la mia', logo })))
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))
    // il pulsante "Rimuovi logo" esiste solo se c'è un logo configurato
    fireEvent.click(await screen.findByText('Rimuovi logo'))

    expect(await screen.findByText('Logo rimosso')).toBeInTheDocument()
  })
})

describe('SettingsPage (AG2: tab Avanzate — modulo agent/MCP)', () => {
  it('RENDER la sezione Agent con il toggle (disattivato di default) e l\'endpoint MCP', async () => {
    mockFetch(settingsHandler(advancedHandler()))
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))

    const toggle = (await screen.findByLabelText('Abilita modulo agent')) as HTMLInputElement
    expect(toggle.checked).toBe(false)
    expect(screen.getByText('Agent (MCP)')).toBeInTheDocument()
    // l'endpoint MCP è mostrato in un <code> (es. http://localhost/mcp)
    expect(screen.getByText(/\/mcp$/)).toBeInTheDocument()
  })

  it('SALVA il toggle agent abilitato (PUT /api/admin/advanced con agentEnabled=true)', async () => {
    const { calls } = mockFetch(settingsHandler(advancedHandler()))
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))
    fireEvent.click(await screen.findByLabelText('Abilita modulo agent'))
    fireEvent.click(screen.getByText('Salva'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/admin/advanced' && c.init?.method === 'PUT')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'PUT')!.init!.body as string)
    expect(body.agentEnabled).toBe(true)
  })

  it('CARICA lo stato effettivo agentEnabled=true dal GET (toggle attivo)', async () => {
    mockFetch(settingsHandler(advancedHandler({ agentEnabled: true })))
    renderSettings()

    fireEvent.click(await screen.findByText('Avanzate'))

    const toggle = (await screen.findByLabelText('Abilita modulo agent')) as HTMLInputElement
    expect(toggle.checked).toBe(true)
  })
})

describe('SettingsPage (AM5, TAM5.2: tab Backup)', () => {
  const backupExportBody = {
    version: 1,
    exportedAt: '2026-11-17T23:00:00',
    books: [
      { id: 1, title: 'Dune', author: 'Frank Herbert', isbn: null, publishedDate: '1965-08-01', genre: 'Fantasy', status: 'AVAILABLE', copies: 2, language: 'English' }
    ],
    members: [
      { id: 1, firstName: 'Mario', lastName: 'Rossi', email: 'mario@example.com', phone: null, registrationDate: '2026-01-01', active: true }
    ],
    loans: [
      { id: 1, bookId: 1, memberId: 1, checkoutDate: '2026-01-02', dueDate: '2026-01-16', returnDate: null, status: 'PENDING' }
    ],
    users: [
      { id: 1, username: 'admin', role: 'ADMIN', active: true, salt: 's', passwordHash: 'h', avatar: null, createdAt: '2026-01-01T09:00:00' }
    ]
  }

  function backupHandler(
    overrides?: (url: string, init?: RequestInit) => { status: number; body?: unknown } | undefined
  ) {
    return (url: string, init?: RequestInit) => {
      if (overrides) {
        const r = overrides(url, init)
        if (r) return r
      }
      if (url.startsWith('/api/admin/users?')) return { status: 200, body: page(2, users) }
      if (url === '/api/admin/backup/export') return { status: 200, body: backupExportBody }
      return { status: 404, body: { message: 'Risorsa non trovata' } }
    }
  }

  function selectFile(content: string) {
    const fileInput = document.querySelector('input[type=file]')!
    // il File di jsdom non implementa text(): sostituto minimale con lo stesso contratto
    const file = { name: 'backup.json', text: () => Promise.resolve(content) } as unknown as File
    fireEvent.change(fileInput, { target: { files: [file] } })
  }

  // jsdom non implementa URL.createObjectURL né la navigazione dell'anchor
  beforeEach(() => {
    vi.unstubAllGlobals()
    Object.assign(URL, {
      createObjectURL: vi.fn(() => 'blob:fake'),
      revokeObjectURL: vi.fn()
    })
    vi.spyOn(HTMLElement.prototype, 'click').mockImplementation(() => {})
  })

  it('RENDER la tab Backup con i pulsanti Esporta/Importa', async () => {
    mockFetch(backupHandler())
    renderSettings()

    fireEvent.click(await screen.findByText('Backup'))
    expect(screen.getByText('Esporta backup')).toBeInTheDocument()
    expect(screen.getByText('Importa backup')).toBeInTheDocument()
  })

  it('ESPORTA il backup (GET /api/admin/backup/export → download JSON + toast)', async () => {
    const { calls } = mockFetch(backupHandler())
    renderSettings()

    fireEvent.click(await screen.findByText('Backup'))
    fireEvent.click(screen.getByText('Esporta backup'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/admin/backup/export')).toBe(true)
    })
    expect(await screen.findByText('Backup esportato')).toBeInTheDocument()
  })

  it('IMPORTA un backup valido (dialog di conferma → POST 200 → toast con i conteggi)', async () => {
    const importResp = { books: 1, members: 1, loans: 1, users: 1 }
    const { calls } = mockFetch(
      backupHandler((url, init) =>
        url === '/api/admin/backup/import' && init?.method === 'POST' ? { status: 200, body: importResp } : undefined
      )
    )
    renderSettings()

    fireEvent.click(await screen.findByText('Backup'))
    selectFile(JSON.stringify(backupExportBody))

    // dialog di conferma con i conteggi delle righe
    expect(await screen.findByText('Importare il backup?')).toBeInTheDocument()
    expect(screen.getByText(/Il backup contiene 1 libri, 1 iscritti, 1 prestiti e 1 utenti/)).toBeInTheDocument()

    fireEvent.click(screen.getByText('Importa'))

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/admin/backup/import' && c.init?.method === 'POST')).toBe(true)
    })
    const body = JSON.parse(calls.find(c => c.init?.method === 'POST')!.init!.body as string)
    expect(body.books).toHaveLength(1)
    expect(body.users).toHaveLength(1)
    expect(await screen.findByText('Backup importato')).toBeInTheDocument()
    expect(screen.getByText('1 libri, 1 iscritti, 1 prestiti e 1 utenti importati.')).toBeInTheDocument()
  })

  it('MOSTRA il toast di errore se l\'import restituisce 400 (dialog rimasto aperto)', async () => {
    mockFetch(
      backupHandler((url, init) =>
        url === '/api/admin/backup/import' && init?.method === 'POST'
          ? { status: 400, body: { message: 'Import non valida: books[0]: title mancante' } }
          : undefined
      )
    )
    renderSettings()

    fireEvent.click(await screen.findByText('Backup'))
    selectFile(JSON.stringify(backupExportBody))
    await screen.findByText('Importare il backup?')
    fireEvent.click(screen.getByText('Importa'))

    expect(await screen.findByText('Import non valida: books[0]: title mancante')).toBeInTheDocument()
    // il dialog resta aperto per permettere la correzione
    expect(screen.getByText('Importare il backup?')).toBeInTheDocument()
  })

  it('RIFIUTA un file che non è un JSON di backup valido', async () => {
    mockFetch(backupHandler())
    renderSettings()

    fireEvent.click(await screen.findByText('Backup'))
    selectFile('questo non è un json')

    expect(await screen.findByText('File non valido')).toBeInTheDocument()
  })
})

describe('SettingsPage (AM11, TAM11.3: zona a rischio reset)', () => {
  function resetHandler(
    overrides?: (url: string, init?: RequestInit) => { status: number; body?: unknown } | undefined
  ) {
    return (url: string, init?: RequestInit) => {
      if (overrides) {
        const r = overrides(url, init)
        if (r) return r
      }
      if (url === '/api/admin/settings' && init?.method !== 'PUT') {
        return { status: 200, body: { dbType: 'h2', jdbcUrl: 'jdbc:h2:file:./data/librarydb' } }
      }
      if (url === '/api/admin/advanced') {
        return { status: 200, body: { loanDays: 14, csvDelimiter: ',' } }
      }
      return { status: 404, body: { message: 'Risorsa non trovata' } }
    }
  }

  it('RENDER la zona a rischio nella tab Database con il pulsante Reset database', async () => {
    mockFetch(resetHandler())
    renderSettings()

    fireEvent.click(await screen.findByText('Database'))

    expect(await screen.findByText('Zona a rischio')).toBeInTheDocument()
    expect(screen.getByText('Reset database')).toBeInTheDocument()
  })

  it('CONFERMA il reset solo digitando RESET (doppia conferma) e chiama POST /api/admin/reset', async () => {
    const { calls } = mockFetch(
      resetHandler((url, init) =>
        url === '/api/admin/reset' && init?.method === 'POST'
          ? { status: 200, body: { loans: 1, books: 1, members: 1, users: 2 } }
          : undefined
      )
    )
    renderSettings()

    fireEvent.click(await screen.findByText('Database'))
    fireEvent.click(await screen.findByText('Reset database'))

    // dialog di warning con la conferma da digitare
    const dialog = await screen.findByRole('dialog')
    expect(dialog).toHaveTextContent('Azzerare il database?')

    // il pulsante di conferma resta disabilitato finché non digiti RESET
    const confirmBtn = screen.getByText('Reset')
    expect(confirmBtn).toBeDisabled()
    fireEvent.change(screen.getByLabelText('Conferma digitando RESET'), { target: { value: 'reset' } })
    expect(confirmBtn).toBeDisabled()
    fireEvent.change(screen.getByLabelText('Conferma digitando RESET'), { target: { value: 'RESET' } })
    expect(confirmBtn).toBeEnabled()

    fireEvent.click(confirmBtn)

    await waitFor(() => {
      expect(calls.some(c => c.url === '/api/admin/reset' && c.init?.method === 'POST')).toBe(true)
    })
    expect(await screen.findByText('Database azzerato')).toBeInTheDocument()
    expect(screen.getByText('Tutti i dati sono stati eliminati. Accedi con admin/admin.')).toBeInTheDocument()
    // il dialog si chiude al successo
    expect(screen.queryByText('Azzerare il database?')).not.toBeInTheDocument()
  })

  it('MOSTRA il toast di errore se il reset fallisce (dialog rimasto aperto)', async () => {
    mockFetch(
      resetHandler((url, init) =>
        url === '/api/admin/reset' && init?.method === 'POST'
          ? { status: 400, body: { message: 'Simulazione di errore' } }
          : undefined
      )
    )
    renderSettings()

    fireEvent.click(await screen.findByText('Database'))
    fireEvent.click(await screen.findByText('Reset database'))

    await screen.findByRole('dialog')
    fireEvent.change(screen.getByLabelText('Conferma digitando RESET'), { target: { value: 'RESET' } })
    fireEvent.click(screen.getByText('Reset'))

    expect(await screen.findByText('Errore')).toBeInTheDocument()
    expect(screen.getByText('Simulazione di errore')).toBeInTheDocument()
    // il dialog resta aperto per permettere il riprova
    expect(screen.getByText('Azzerare il database?')).toBeInTheDocument()
  })
})
