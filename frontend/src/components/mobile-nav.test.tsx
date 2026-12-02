import { afterEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, screen } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { MobileNav } from './mobile-nav'
import { renderWithProviders } from '../test/test-utils'
import { setSession } from '../lib/auth'

function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{location.pathname}</div>
}

function renderMobileNav(role: 'ADMIN' | 'OPERATOR', initial = '/') {
  setSession({ token: 'tok-1', username: role === 'ADMIN' ? 'admin' : 'op', role })
  return renderWithProviders(
    <MemoryRouter initialEntries={[initial]}>
      <MobileNav />
      <LocationProbe />
    </MemoryRouter>
  )
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('MobileNav (UX6 TAG6.1: voci main + tab "Altro")', () => {
  it('RENDER 7 tab nella bottom bar: 6 voci main + "Altro" (ruolo ADMIN)', () => {
    renderMobileNav('ADMIN')

    const nav = document.querySelector('nav')
    expect(nav).not.toBeNull()
    const tabs = nav ? Array.from(nav.children) : []
    expect(tabs).toHaveLength(7)
    for (const label of ['Home', 'Libri', 'Iscritti', 'Prestiti', 'Posizioni', 'Assistente', 'Altro']) {
      expect(screen.getByText(label)).toBeInTheDocument()
    }
  })

  it('NON RENDER le voci della zona utente direttamente nella bottom bar', () => {
    renderMobileNav('ADMIN')

    const nav = document.querySelector('nav')
    const navText = nav ? nav.textContent ?? '' : ''
    for (const label of ['Profilo', 'Impostazioni', 'Notifiche email', 'Guida', 'Esci']) {
      expect(navText).not.toContain(label)
    }
  })

  it('APRE il pannello "Altro" con le voci della zona utente filtrate per ruolo (ADMIN: Profilo, Impostazioni, Notifiche, Guida, Esci)', () => {
    renderMobileNav('ADMIN')

    fireEvent.click(screen.getByText('Altro'))

    const panel = screen.getByRole('dialog')
    expect(panel).toHaveAccessibleName('Altro')
    for (const label of ['Profilo', 'Impostazioni', 'Notifiche email', 'Guida', 'Esci']) {
      expect(panel.textContent).toContain(label)
    }
  })

  it('FILTRA le voci del pannello per ruolo (OPERATOR: solo Profilo, Guida, Esci)', () => {
    renderMobileNav('OPERATOR')

    fireEvent.click(screen.getByText('Altro'))

    const panel = screen.getByRole('dialog')
    expect(panel.textContent).toContain('Profilo')
    expect(panel.textContent).toContain('Guida')
    expect(panel.textContent).toContain('Esci')
    expect(panel.textContent).not.toContain('Impostazioni')
    expect(panel.textContent).not.toContain('Notifiche email')
  })

  it('NAVIGA alla voce scelta nel pannello e lo chiude', () => {
    renderMobileNav('ADMIN')

    fireEvent.click(screen.getByText('Altro'))
    fireEvent.click(screen.getByText('Profilo'))

    expect(screen.getByTestId('location')).toHaveTextContent('/profilo')
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('CHIUDE il pannello con il pulsante Chiudi', () => {
    renderMobileNav('ADMIN')

    fireEvent.click(screen.getByText('Altro'))
    expect(screen.getByRole('dialog')).toBeInTheDocument()

    fireEvent.click(screen.getByLabelText('Chiudi'))
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('CHIUDE il pannello cliccando sul backdrop', () => {
    renderMobileNav('ADMIN')

    fireEvent.click(screen.getByText('Altro'))
    const panel = screen.getByRole('dialog')
    expect(panel).toBeInTheDocument()

    fireEvent.mouseDown(panel)
    expect(screen.queryByRole('dialog')).toBeNull()
  })
})
