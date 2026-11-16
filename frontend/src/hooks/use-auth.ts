import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import { clearSession, setSession } from '../lib/auth'
import type { components } from '../client/types'

/** FE9: tipi generati da /v3/api-docs (niente tipi mantenuti a mano). */
export type LoginReq = components['schemas']['AuthRequest']
export type LoginRes = components['schemas']['LoginResponse']

/** FE9: login — al successo persiste la sessione in localStorage. */
export function useLogin() {
  return useMutation({
    mutationFn: ({ username, password }: LoginReq) =>
      api<LoginRes>('/api/auth/login', {
        method: 'POST',
        body: JSON.stringify({ username, password })
      }),
    onSuccess: data => {
      if (data.token) {
        setSession({
          token: data.token,
          username: data.username ?? '',
          role: data.role ?? ''
        })
      }
    }
  })
}

/** FE9: logout — invalida il token lato API e rimuove la sessione locale. */
export function useLogout() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => api<void>('/api/auth/logout', { method: 'POST' }),
    onSuccess: () => {
      clearSession()
      queryClient.clear()
    }
    // se il token è già scaduto il wrapper gestisce 401 (clear + redirect)
  })
}
