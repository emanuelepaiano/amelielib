import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

/** AG8 (TAG8.3): tipi generati da /v3/api-docs per gli allegati dell'assistente. */
export type Attachment = components['schemas']['AttachmentResponse']

/**
 * AG8 (TAG8.3): elenco degli allegati di una conversazione
 * (`GET /api/assistant/conversations/{id}/attachments`, ordine cronologico);
 * disabilitato se `conversationId` è nullo.
 */
export function useAssistantAttachments(conversationId: string | null) {
  return useQuery({
    queryKey: ['assistant-attachments', conversationId],
    queryFn: () => api<Attachment[]>(`/api/assistant/conversations/${conversationId}/attachments`),
    enabled: conversationId !== null
  })
}

/**
 * AG8 (TAG8.3): upload (multipart, parte `file`) ed eliminazione di un allegato
 * di una conversazione; ogni successo invalida l'elenco degli allegati.
 */
export function useAssistantAttachmentMutations(conversationId: string | null) {
  const qc = useQueryClient()
  return {
    upload: useMutation({
      mutationFn: (file: File) => {
        const form = new FormData()
        form.append('file', file)
        return api<Attachment>(`/api/assistant/conversations/${conversationId}/attachments`, {
          method: 'POST',
          body: form
        })
      },
      onSuccess: () => {
        void qc.invalidateQueries({ queryKey: ['assistant-attachments'] })
      }
    }),
    remove: useMutation({
      mutationFn: (attachmentId: string) =>
        api<void>(`/api/assistant/conversations/${conversationId}/attachments/${attachmentId}`, {
          method: 'DELETE'
        }),
      onSuccess: () => {
        void qc.invalidateQueries({ queryKey: ['assistant-attachments'] })
      }
    })
  }
}
