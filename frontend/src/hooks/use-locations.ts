import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

/** AM7: posizioni dei libri (scaffali/corridoi). */
export type Location = components['schemas']['LocationResponse']
export type LocationReq = components['schemas']['LocationRequest']
export type LocationPage = components['schemas']['PageLocationResponse']

export const LOCATION_PAGE_SIZE = 5

export interface LocationFilters {
  /** Parametro `q` dell'API (sottoset case-insensitive su nome o corridio). */
  q?: string
  page: number
  size: number
}

export function useLocations(filters: LocationFilters) {
  const params = new URLSearchParams()
  if (filters.q) params.set('q', filters.q)
  params.set('page', String(filters.page))
  params.set('size', String(filters.size))
  return useQuery({
    queryKey: ['locations', filters],
    queryFn: () => api<LocationPage>(`/api/locations?${params.toString()}`),
    // durante il caricamento di una nuova pagina mantiene i dati precedenti
    placeholderData: (prev) => prev
  })
}

/** Tutte le posizioni (per il selettore del form libro e il filtro della pagina Libri). */
export function useAllLocations() {
  return useQuery({
    queryKey: ['locations', 'all'],
    queryFn: () => api<LocationPage>('/api/locations?page=0&size=1000'),
    staleTime: 30_000
  })
}

export function useLocationMutations() {
  const qc = useQueryClient()
  const invalidate = () => qc.invalidateQueries({ queryKey: ['locations'] })
  return {
    create: useMutation({
      mutationFn: (location: LocationReq) => api<Location>('/api/locations', { method: 'POST', body: JSON.stringify(location) }),
      onSuccess: invalidate
    }),
    update: useMutation({
      mutationFn: ({ id, location }: { id: number; location: LocationReq }) =>
        api<Location>(`/api/locations/${id}`, { method: 'PUT', body: JSON.stringify(location) }),
      onSuccess: invalidate
    }),
    remove: useMutation({
      mutationFn: (id: number) => api<void>(`/api/locations/${id}`, { method: 'DELETE' }),
      onSuccess: invalidate
    })
  }
}
