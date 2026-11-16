import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import { clearSession, setSession } from '../lib/auth'

export interface LoginResult {
  token: string
  username: string
  role: string
  expiresAt: string
}

/** FE9: login — al successo persiste la sessione in localStorage. */
export function useLogin() {
  return useMutation({
    mutationFn: ({ username, password }: { username: string; password: string }) =>
      api<LoginResult>('/api/auth/login', {
        method: 'POST',
        body: JSON.stringify({ username, password })
      }),
    onSuccess: data =>
      setSession({ token: data.token, username: data.username, role: data.role })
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
