import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

/**
 * AV1: dati dell'utente autenticato (username, ruolo, avatar).
 * Sempre freschi (staleTime basso): l'avatar può cambiare in Profilo.
 */
export type Me = components['schemas']['MeResponse']

export const ME_KEY = ['me'] as const

export function useMe() {
  return useQuery({
    queryKey: ME_KEY,
    queryFn: () => api<Me>('/api/auth/me'),
    staleTime: 30_000
  })
}

/** AV1: imposta l'avatar (data URL base64) → invalida la query `me`. */
export function useSaveAvatar() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (avatar: string) =>
      api<void>('/api/auth/avatar', {
        method: 'PUT',
        body: JSON.stringify({ avatar })
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ME_KEY })
    }
  })
}

/** AV1: rimuove l'avatar → invalida la query `me`. */
export function useRemoveAvatar() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => api<void>('/api/auth/avatar', { method: 'DELETE' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ME_KEY })
    }
  })
}
