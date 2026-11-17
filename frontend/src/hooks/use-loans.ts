import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

export type Loan = components['schemas']['LoanResponse']
export type LoanReq = components['schemas']['LoanRequest']
export type LoanPage = components['schemas']['PageLoanResponse']

export const LOAN_PAGE_SIZE = 5

export interface LoanFilters {
  status?: Loan['status']
  /** `overdue=true` → solo prestiti PENDING con scadenza passata. */
  overdue?: boolean
  /** `q`: ricerca per titolo/autore del libro o nome/cognome dell'iscritto. */
  query?: string
  /** FE6: ordinamento (parametro `sort` dell'API, es. "dueDate,asc"). */
  sort?: string
  page: number
  size: number
}

export function useLoans(filters: LoanFilters) {
  const params = new URLSearchParams()
  if (filters.status) params.set('status', filters.status)
  if (filters.overdue) params.set('overdue', 'true')
  if (filters.query) params.set('q', filters.query)
  if (filters.sort) params.set('sort', filters.sort)
  params.set('page', String(filters.page))
  params.set('size', String(filters.size))
  return useQuery({
    queryKey: ['loans', filters],
    queryFn: () => api<LoanPage>(`/api/loans?${params.toString()}`),
    // durante il caricamento di una nuova pagina mantiene i dati precedenti
    placeholderData: (prev) => prev
  })
}

/** Totale prestiti per il badge nella sidebar. */
export function useLoansTotal() {
  return useQuery({
    queryKey: ['loans', 'total'],
    queryFn: () => api<LoanPage>('/api/loans?page=0&size=1'),
    staleTime: 30_000
  })
}

/** Prestiti PENDING per la dashboard (stat e "prestiti recenti"). */
export function usePendingLoans(size = 50) {
  return useQuery({
    queryKey: ['loans', 'pending', size],
    queryFn: () => api<LoanPage>(`/api/loans?status=PENDING&page=0&size=${size}`),
    staleTime: 30_000
  })
}

export function useLoanMutations() {
  const qc = useQueryClient()
  const invalidate = () => {
    qc.invalidateQueries({ queryKey: ['loans'] })
    // il check-out/return cambia anche lo stato del libro
    qc.invalidateQueries({ queryKey: ['books'] })
  }
  return {
    create: useMutation({
      mutationFn: (loan: LoanReq) => api<Loan>('/api/loans', { method: 'POST', body: JSON.stringify(loan) }),
      onSuccess: invalidate
    }),
    // return atomico: prestito → RETURNED, libro → AVAILABLE
    retake: useMutation({
      mutationFn: (id: number) => api<Loan>(`/api/loans/${id}/return`, { method: 'POST' }),
      onSuccess: invalidate
    }),
    // LE1: estende un prestito attivo a una nuova data di scadenza
    extend: useMutation({
      mutationFn: ({ id, dueDate }: { id: number; dueDate: string }) =>
        api<Loan>(`/api/loans/${id}/extend`, { method: 'POST', body: JSON.stringify({ dueDate }) }),
      onSuccess: invalidate
    })
  }
}
