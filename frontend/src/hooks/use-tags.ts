import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

/** AM15: tag (etichette) applicabili ai libri. */
export type Tag = components['schemas']['TagResponse']
export type TagReq = components['schemas']['TagRequest']
export type TagPage = components['schemas']['PageTagResponse']

export interface TagFilters {
  /** Parametro `q` dell'API (sottoset case-insensitive sul nome). */
  q?: string
  page: number
  size: number
}

export function useTags(filters: TagFilters) {
  const params = new URLSearchParams()
  if (filters.q) params.set('q', filters.q)
  params.set('page', String(filters.page))
  params.set('size', String(filters.size))
  return useQuery({
    queryKey: ['tags', filters],
    queryFn: () => api<TagPage>(`/api/tags?${params.toString()}`),
    // durante il caricamento di una nuova pagina mantiene i dati precedenti
    placeholderData: (prev) => prev
  })
}

/** Tutti i tag (per il filtro della pagina Libri e il campo chip del form libro). */
export function useAllTags() {
  return useQuery({
    queryKey: ['tags', 'all'],
    queryFn: () => api<TagPage>('/api/tags?page=0&size=1000'),
    staleTime: 30_000
  })
}

export function useTagMutations() {
  const qc = useQueryClient()
  const invalidate = () => qc.invalidateQueries({ queryKey: ['tags'] })
  return {
    create: useMutation({
      mutationFn: (tag: TagReq) => api<Tag>('/api/tags', { method: 'POST', body: JSON.stringify(tag) }),
      onSuccess: invalidate
    }),
    update: useMutation({
      mutationFn: ({ id, tag }: { id: number; tag: TagReq }) =>
        api<Tag>(`/api/tags/${id}`, { method: 'PUT', body: JSON.stringify(tag) }),
      onSuccess: invalidate
    }),
    remove: useMutation({
      mutationFn: (id: number) => api<void>(`/api/tags/${id}`, { method: 'DELETE' }),
      onSuccess: invalidate
    })
  }
}
