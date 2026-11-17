import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/react'
import { Pagination } from './pagination'

describe('Pagination', () => {
  it('SUCCESSIVE invoca onPage con l\'indice 0-based (1 → 1)', () => {
    const onPage = vi.fn()
    render(<Pagination page={1} pages={3} from={1} to={5} total={12} onPage={onPage} />)

    fireEvent.click(screen.getByRole('button', { name: 'Pagina successiva' }))

    expect(onPage).toHaveBeenCalledWith(1)
  })

  it('PRECEDENTE invoca onPage con l\'indice 0-based (2 → 0)', () => {
    const onPage = vi.fn()
    render(<Pagination page={2} pages={3} from={6} to={10} total={12} onPage={onPage} />)

    fireEvent.click(screen.getByRole('button', { name: 'Pagina precedente' }))

    expect(onPage).toHaveBeenCalledWith(0)
  })

  it('DISABILITA il pulsante precedente sulla prima pagina', () => {
    render(<Pagination page={1} pages={3} from={1} to={5} total={12} onPage={() => {}} />)
    expect(screen.getByRole('button', { name: 'Pagina precedente' })).toBeDisabled()
  })

  it('DISABILITA il pulsante successiva sull\'ultima pagina', () => {
    render(<Pagination page={3} pages={3} from={11} to={12} total={12} onPage={() => {}} />)
    expect(screen.getByRole('button', { name: 'Pagina successiva' })).toBeDisabled()
  })
})
