import { useMutation } from '@tanstack/react-query'
import { api } from '../lib/api'

/** AM4 (TAM4.4): cambio password propria (POST /api/auth/password, AM2). */
export function useChangePassword() {
  return useMutation({
    mutationFn: ({ oldPassword, newPassword }: { oldPassword: string; newPassword: string }) =>
      api<void>('/api/auth/password', {
        method: 'POST',
        body: JSON.stringify({ oldPassword, newPassword })
      })
  })
}
