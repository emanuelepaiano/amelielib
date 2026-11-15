import { render, type RenderOptions } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { ReactNode, createElement } from 'react'
import { ToastProvider } from '../lib/toast'

/**
 * Render helper: avvolge i componenti con QueryClient (no retry per test
 * deterministici) e ToastProvider, come nell'app.
 */
export function renderWithProviders(ui: ReactNode, options?: RenderOptions) {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false, staleTime: 0, refetchOnWindowFocus: false }
    }
  })
  return render(
    createElement(
      QueryClientProvider,
      { client: queryClient },
      createElement(ToastProvider, null, ui)
    ),
    options
  )
}

/** Pagina Spring Data come quella dell'API v1.0.0 (sottinsieme dei campi). */
export function page(totalElements: number, content: unknown[], size = 5) {
  return {
    content,
    totalElements,
    totalPages: Math.ceil(totalElements / size),
    size,
    number: 0,
    first: true,
    last: totalElements <= size,
    empty: totalElements === 0
  }
}
