import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

/**
 * NS3 (TNS3.1): tipi generati da /v3/api-docs per le notifiche email
 * (NS1/NS2: template, anteprima, invio, email di test).
 */
export type Template = components['schemas']['TemplateResponse']
export type TemplateReq = components['schemas']['TemplateUpdateRequest']
export type PreviewReq = components['schemas']['PreviewRequest']
export type PreviewResp = components['schemas']['PreviewResponse']
export type SendReq = components['schemas']['SendNotificationRequest']
export type SendResp = components['schemas']['SendNotificationResponse']
export type SendDetail = components['schemas']['SendDetail']

/** NS2: template email (memorizzati in `data/amelilib-templates.json`, solo ADMIN). */
export function useTemplates() {
  return useQuery({
    queryKey: ['notifications', 'templates'],
    queryFn: () => api<Template[]>('/api/notifications/templates'),
    staleTime: 30_000
  })
}

/** Mutazioni notifiche: salvataggio template, anteprima, invio, email di test. */
export function useNotificationMutations() {
  const qc = useQueryClient()
  const invalidate = () => qc.invalidateQueries({ queryKey: ['notifications'] })
  return {
    /** NS2: personalizza un template (l'id è immutabile). */
    saveTemplate: useMutation({
      mutationFn: ({ id, template }: { id: string; template: TemplateReq }) =>
        api<Template>(`/api/notifications/templates/${id}`, { method: 'PUT', body: JSON.stringify(template) }),
      onSuccess: invalidate
    }),
    /** NS2: rende un template per un iscritto senza inviare nulla. */
    preview: useMutation({
      mutationFn: (req: PreviewReq) =>
        api<PreviewResp>('/api/notifications/preview', { method: 'POST', body: JSON.stringify(req) })
    }),
    /** NS2: invia un template a un gruppo di iscritti (OVERDUE o MEMBERS). */
    send: useMutation({
      mutationFn: (req: SendReq) =>
        api<SendResp>('/api/notifications/send', { method: 'POST', body: JSON.stringify(req) })
    }),
    /** NS1: email di test per verificare la configurazione SMTP. */
    testMail: useMutation({
      mutationFn: (to: string) =>
        api<Record<string, string>>('/api/admin/notifications/test', { method: 'POST', body: JSON.stringify({ to }) })
    })
  }
}
