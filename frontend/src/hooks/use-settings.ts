import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

/** AM4 (TAM4.3): tipi generati da /v3/api-docs (niente tipi mantenuti a mano). */
export type DbSettings = components['schemas']['DbSettingsResponse']
export type DbSettingsReq = components['schemas']['DbSettingsRequest']
export type Advanced = components['schemas']['AdvancedSettingsResponse']
export type AdvancedReq = components['schemas']['AdvancedSettingsRequest']

/** Engine supportati (stessi nomi dei profili Spring, AM3). */
export const DB_TYPES = ['h2', 'sqlite', 'postgres', 'mysql'] as const
export type DbType = (typeof DB_TYPES)[number]

/** AM11 (TAM11.1): risposta di POST /api/admin/reset — conteggi dei record eliminati. */
export type ResetResp = components['schemas']['ResetResponse']

/** La API maschera la password nella risposta: se non ne inserisci una nuova, resta invariata. */
export const PASSWORD_MASK = '••••••'

/** GET /api/admin/settings — configurazione database corrente. */
export function useDbSettings() {
  return useQuery({
    queryKey: ['db-settings'],
    queryFn: () => api<DbSettings>('/api/admin/settings')
  })
}

/** GET /api/admin/advanced — impostazioni avanzate (durata predefinita del prestito). */
export function useAdvanced() {
  return useQuery({
    queryKey: ['advanced-settings'],
    queryFn: () => api<Advanced>('/api/admin/advanced')
  })
}

/** PUT /api/admin/settings — salva la configurazione (nuovo engine attivo dopo il restart). */
export function useSaveDbSettings() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (req: DbSettingsReq) =>
      api<DbSettings>('/api/admin/settings', { method: 'PUT', body: JSON.stringify(req) }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['db-settings'] })
  })
}

/** PUT /api/admin/advanced — salva le impostazioni avanzate (inclusi brand AM13). */
export function useSaveAdvanced() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (req: AdvancedReq) =>
      api<Advanced>('/api/admin/advanced', { method: 'PUT', body: JSON.stringify(req) }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['advanced-settings'] })
      // AM13: il brand della sidebar viene da /api/brand (stesso store di settings)
      qc.invalidateQueries({ queryKey: ['brand'] })
    }
  })
}

/** AM13: DELETE /api/admin/advanced/logo — rimuove il logo personalizzato. */
export function useRemoveLogo() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: () => api<void>('/api/admin/advanced/logo', { method: 'DELETE' }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['advanced-settings'] })
      qc.invalidateQueries({ queryKey: ['brand'] })
    }
  })
}

/**
 * AM11 (TAM11.1): POST /api/admin/reset — azzera i dati di business e ricrea
 * admin/admin. Non invalida query: dopo il successo tutte le sessioni sono
 * invalidate lato server e la UI torna alla schermata di login.
 */
export function useResetDb() {
  return useMutation({
    mutationFn: () => api<ResetResp>('/api/admin/reset', { method: 'POST' })
  })
}
