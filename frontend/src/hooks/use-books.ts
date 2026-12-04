import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

export type Book = components['schemas']['BookResponse']
export type BookReq = components['schemas']['BookRequest']
export type BookPage = components['schemas']['PageBookResponse']


export interface BookFilters {
  /** Ricerca per titolo (parametro `title` dell'API). */
  title?: string
  /** FE8: filtro per lingua (parametro `language` dell'API, sottoset case-insensitive). */
  language?: string
  /** AM6: filtro per genere (parametro `genre` dell'API, sottoset case-insensitive). */
  genre?: string
  /** AM7: filtro per posizione (parametro `locationId` dell'API, ID esatto). */
  locationId?: number
  /** AM15: filtro per tag (parametro `tag` dell'API, nome esatto case-insensitive). */
  tag?: string
  status?: Book['status']
  /** FE6: ordinamento (parametro `sort` dell'API, es. "title,desc"). */
  sort?: string
  page: number
  size: number
}

export function useBooks(filters: BookFilters) {
  const params = new URLSearchParams()
  if (filters.title) params.set('title', filters.title)
  if (filters.language) params.set('language', filters.language)
  if (filters.genre) params.set('genre', filters.genre)
  if (filters.locationId !== undefined) params.set('locationId', String(filters.locationId))
  if (filters.tag) params.set('tag', filters.tag)
  if (filters.status) params.set('status', filters.status)
  if (filters.sort) params.set('sort', filters.sort)
  params.set('page', String(filters.page))
  params.set('size', String(filters.size))
  return useQuery({
    queryKey: ['books', filters],
    queryFn: () => api<BookPage>(`/api/books?${params.toString()}`),
    // durante il caricamento di una nuova pagina mantiene i dati precedenti
    // (evita il flash "Caricamento…" e il clamp della pagina fuori range)
    placeholderData: (prev) => prev
  })
}

/** Dettaglio singolo libro (UX3: popup informazioni nella pagina Prestiti). */
export function useBookDetail(id: number | null) {
  return useQuery({
    queryKey: ['books', 'detail', id],
    queryFn: () => api<Book>(`/api/books/${id}`),
    enabled: id != null,
    staleTime: 30_000
  })
}

/** Totale libri per il badge nella sidebar (paginazione minima). */
export function useBooksTotal() {
  return useQuery({
    queryKey: ['books', 'total'],
    queryFn: () => api<BookPage>('/api/books?page=0&size=1'),
    staleTime: 30_000
  })
}

export function useBookMutations() {
  const qc = useQueryClient()
  const invalidate = () => qc.invalidateQueries({ queryKey: ['books'] })
  return {
    create: useMutation({
      mutationFn: (book: BookReq) => api<Book>('/api/books', { method: 'POST', body: JSON.stringify(book) }),
      onSuccess: invalidate
    }),
    update: useMutation({
      mutationFn: ({ id, book }: { id: number; book: BookReq }) =>
        api<Book>(`/api/books/${id}`, { method: 'PUT', body: JSON.stringify(book) }),
      onSuccess: invalidate
    }),
    remove: useMutation({
      mutationFn: (id: number) => api<void>(`/api/books/${id}`, { method: 'DELETE' }),
      onSuccess: invalidate
    })
  }
}
