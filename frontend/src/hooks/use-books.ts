import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

export type Book = components['schemas']['BookResponse']
export type BookReq = components['schemas']['BookRequest']
export type BookPage = components['schemas']['PageBookResponse']

export const BOOK_PAGE_SIZE = 5

export interface BookFilters {
  /** Ricerca per titolo (parametro `title` dell'API). */
  title?: string
  status?: Book['status']
  page: number
  size: number
}

export function useBooks(filters: BookFilters) {
  const params = new URLSearchParams()
  if (filters.title) params.set('title', filters.title)
  if (filters.status) params.set('status', filters.status)
  params.set('page', String(filters.page))
  params.set('size', String(filters.size))
  return useQuery({
    queryKey: ['books', filters],
    queryFn: () => api<BookPage>(`/api/books?${params.toString()}`)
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
