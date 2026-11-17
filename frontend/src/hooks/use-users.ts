import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

/** AM4 (TAM4.2): tipi generati da /v3/api-docs (niente tipi mantenuti a mano). */
export type User = components['schemas']['UserResponse']
export type UserCreateReq = components['schemas']['UserCreateRequest']
export type UserUpdateReq = components['schemas']['UserUpdateRequest']
export type UserPage = components['schemas']['PageUserResponse']

export const USER_PAGE_SIZE = 5

export interface UserFilters {
  /** Param `q` dell'API (sottoset case-insensitive sull'username). */
  q?: string
  page: number
  size: number
}

export function useUsers(filters: UserFilters) {
  const params = new URLSearchParams()
  if (filters.q) params.set('q', filters.q)
  params.set('page', String(filters.page))
  params.set('size', String(filters.size))
  return useQuery({
    queryKey: ['users', filters],
    queryFn: () => api<UserPage>(`/api/admin/users?${params.toString()}`),
    // durante il caricamento di una nuova pagina mantiene i dati precedenti
    placeholderData: (prev) => prev
  })
}

export function useUserMutations() {
  const qc = useQueryClient()
  const invalidate = () => qc.invalidateQueries({ queryKey: ['users'] })
  return {
    create: useMutation({
      mutationFn: (user: UserCreateReq) =>
        api<User>('/api/admin/users', { method: 'POST', body: JSON.stringify(user) }),
      onSuccess: invalidate
    }),
    update: useMutation({
      mutationFn: ({ id, user }: { id: number; user: UserUpdateReq }) =>
        api<User>(`/api/admin/users/${id}`, { method: 'PUT', body: JSON.stringify(user) }),
      onSuccess: invalidate
    }),
    remove: useMutation({
      mutationFn: (id: number) => api<void>(`/api/admin/users/${id}`, { method: 'DELETE' }),
      onSuccess: invalidate
    })
  }
}
