import { useQuery } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

/** AM13: tipi generati da /v3/api-docs per l'identità dell'app. */
export type Brand = components['schemas']['BrandResponse']

/**
 * AM13: identità dell'app (nome, slogan, logo) — `GET /api/brand`,
 * tutti i ruoli autenticati. `name`/`tagline` sono sempre valorizzati
 * (default `Amelielib` / `la libreria di amelie`); `logo` è la data URL
 * PNG personalizzata o `null`.
 */
export function useBrand() {
  return useQuery({
    queryKey: ['brand'],
    queryFn: () => api<Brand>('/api/brand')
  })
}
