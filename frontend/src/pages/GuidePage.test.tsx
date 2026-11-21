import { describe, expect, it } from 'vitest'
import { screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { GuidePage } from './GuidePage'
import { renderWithProviders } from '../test/test-utils'

describe('GuidePage (UX2: guida con la documentazione del progetto)', () => {
  it('RENDER l\'iframe della documentazione (/docs/index.html)', () => {
    const { container } = renderWithProviders(
      <MemoryRouter>
        <GuidePage />
      </MemoryRouter>
    )

    const frame = container.querySelector('iframe')
    expect(frame).not.toBeNull()
    expect(frame).toHaveAttribute('src', '/docs/index.html')
    expect(screen.getByTitle('Guida')).toBeInTheDocument()
  })
})
