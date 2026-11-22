import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

export type Member = components['schemas']['MemberResponse']
export type MemberReq = components['schemas']['MemberRequest']
export type MemberPage = components['schemas']['PageMemberResponse']


export interface MemberFilters {
  /** Parametri `firstName`/`lastName` dell'API (LIKE contiene). */
  firstName?: string
  lastName?: string
  active?: boolean
  /** FE6: ordinamento (parametro `sort` dell'API, es. "lastName,asc"). */
  sort?: string
  page: number
  size: number
}

export function useMembers(filters: MemberFilters) {
  const params = new URLSearchParams()
  if (filters.firstName) params.set('firstName', filters.firstName)
  if (filters.lastName) params.set('lastName', filters.lastName)
  if (filters.active !== undefined) params.set('active', String(filters.active))
  if (filters.sort) params.set('sort', filters.sort)
  params.set('page', String(filters.page))
  params.set('size', String(filters.size))
  return useQuery({
    queryKey: ['members', filters],
    queryFn: () => api<MemberPage>(`/api/members?${params.toString()}`),
    // durante il caricamento di una nuova pagina mantiene i dati precedenti
    placeholderData: (prev) => prev
  })
}

/** Totale iscritti per il badge nella sidebar. */
export function useMembersTotal() {
  return useQuery({
    queryKey: ['members', 'total'],
    queryFn: () => api<MemberPage>('/api/members?page=0&size=1'),
    staleTime: 30_000
  })
}

/** Dettaglio singolo iscritto (UX3: popup informazioni nella pagina Prestiti). */
export function useMemberDetail(id: number | null) {
  return useQuery({
    queryKey: ['members', 'detail', id],
    queryFn: () => api<Member>(`/api/members/${id}`),
    enabled: id != null,
    staleTime: 30_000
  })
}

/** Iscritti attivi (per il selettore del form di check-out). */
export function useActiveMembers() {
  return useQuery({
    queryKey: ['members', 'active'],
    queryFn: () => api<MemberPage>('/api/members?active=true&page=0&size=1000'),
    staleTime: 30_000
  })
}

export function useMemberMutations() {
  const qc = useQueryClient()
  const invalidate = () => qc.invalidateQueries({ queryKey: ['members'] })
  return {
    create: useMutation({
      mutationFn: (member: MemberReq) => api<Member>('/api/members', { method: 'POST', body: JSON.stringify(member) }),
      onSuccess: invalidate
    }),
    update: useMutation({
      mutationFn: ({ id, member }: { id: number; member: MemberReq }) =>
        api<Member>(`/api/members/${id}`, { method: 'PUT', body: JSON.stringify(member) }),
      onSuccess: invalidate
    }),
    remove: useMutation({
      mutationFn: (id: number) => api<void>(`/api/members/${id}`, { method: 'DELETE' }),
      onSuccess: invalidate
    })
  }
}
