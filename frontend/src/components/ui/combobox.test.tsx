import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/react'
import { useState } from 'react'
import { Combobox } from './combobox'

const FRUITS = ['Banana', 'Mela', 'Mela verde', 'Pesca']

/** Combobox con stato controllato dal "genitore" (come nel LoanForm). */
function renderCombo(initial: string | null = null) {
  return render(
    <StatefulCombo initial={initial} />
  )
}

function StatefulCombo({ initial }: { initial: string | null }) {
  const [selected, setSelected] = useState<string | null>(initial)
  return (
    <Combobox
      items={FRUITS}
      selected={selected}
      onSelect={setSelected}
      onClear={() => setSelected(null)}
      getOptionLabel={f => f}
      filterText={(f, q) => f.toLowerCase().includes(q)}
      placeholder="Cerca…"
      aria-label="Cerca frutta"
    />
  )
}

describe('Combobox', () => {
  it('APRE il dropdown al focus mostrando tutti gli elementi', () => {
    renderCombo()
    fireEvent.focus(screen.getByRole('combobox'))
    for (const f of FRUITS) {
      expect(screen.getByRole('option', { name: f })).toBeInTheDocument()
    }
  })

  it('FILTRA la digitazione in modo case-insensitive', () => {
    renderCombo()
    const input = screen.getByRole('combobox')
    fireEvent.focus(input)
    fireEvent.change(input, { target: { value: 'me' } })
    expect(screen.getByRole('option', { name: 'Mela' })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Mela verde' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Banana' })).not.toBeInTheDocument()
  })

  it("SELEZIONA al click e mostra l'etichetta nell'input", () => {
    renderCombo(null)
    const input = screen.getByRole('combobox')
    fireEvent.focus(input)
    fireEvent.change(input, { target: { value: 'pe' } })
    fireEvent.click(screen.getByRole('option', { name: 'Pesca' }))
    // chiuso: l'input mostra l'elemento selezionato
    expect(input).toHaveValue('Pesca')
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
  })

  it('NAVEGA con le frecce e seleziona con Enter', () => {
    renderCombo(null)
    const input = screen.getByRole('combobox')
    fireEvent.focus(input)
    fireEvent.keyDown(input, { key: 'ArrowDown' })
    fireEvent.keyDown(input, { key: 'ArrowDown' })
    fireEvent.keyDown(input, { key: 'Enter' })
    expect(input).toHaveValue('Mela verde')
  })

  it('CHIUDE il dropdown con Escape', () => {
    renderCombo()
    const input = screen.getByRole('combobox')
    fireEvent.focus(input)
    fireEvent.keyDown(input, { key: 'Escape' })
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
  })

  it('MOSTRA lo stato vuoto quando nessun elemento corrisponde', () => {
    renderCombo()
    const input = screen.getByRole('combobox')
    fireEvent.focus(input)
    fireEvent.change(input, { target: { value: 'zzz' } })
    expect(screen.getByText('Nessun risultato')).toBeInTheDocument()
  })

  it('AZZERA la selezione con il pulsante ×', () => {
    renderCombo('Mela')
    const input = screen.getByRole('combobox')
    expect(input).toHaveValue('Mela')
    fireEvent.click(screen.getByRole('button', { name: 'Azzera' }))
    expect(input).toHaveValue('')
  })

  it('MOSTRA "Caricamento…" quando loading senza elementi', () => {
    render(<Combobox
      items={[]}
      selected={null}
      onSelect={() => {}}
      getOptionLabel={() => ''}
      filterText={() => false}
      loading
      aria-label="Cerca frutta"
    />)
    fireEvent.focus(screen.getByRole('combobox'))
    expect(screen.getByText('Caricamento…')).toBeInTheDocument()
  })
})
