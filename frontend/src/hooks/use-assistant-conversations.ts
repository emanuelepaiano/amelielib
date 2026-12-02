import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

/** AG6 (TAG6.3): tipi generati da /v3/api-docs per le conversazioni dell'assistente. */
export type Conversation = components['schemas']['ConversationResponse']
export type ConversationDetail = components['schemas']['ConversationDetailResponse']
export type ConversationPage = components['schemas']['PageConversationResponse']

/**
 * AG6 (TAG6.3): elenco delle conversazioni dell'utente corrente
 * (`GET /api/assistant/conversations`, `updatedAt` desc, pagina 0).
 */
export function useAssistantConversations() {
  return useQuery({
    queryKey: ['assistant-conversations'],
    queryFn: () => api<ConversationPage>('/api/assistant/conversations?page=0&size=50')
  })
}

/**
 * AG6 (TAG6.3): dettaglio di una conversazione con i messaggi
 * (`GET /api/assistant/conversations/{id}`); disabilitato se `id` è nullo.
 */
export function useAssistantConversation(id: string | null) {
  return useQuery({
    queryKey: ['assistant-conversation', id],
    queryFn: () => api<ConversationDetail>(`/api/assistant/conversations/${id}`),
    enabled: id !== null
  })
}

/** AG6 (TAG6.3): eliminazione di una conversazione (`DELETE`, 204). */
export function useAssistantConversationMutations() {
  const qc = useQueryClient()
  return {
    remove: useMutation({
      mutationFn: (id: string) => api<void>(`/api/assistant/conversations/${id}`, { method: 'DELETE' }),
      onSuccess: () => {
        void qc.invalidateQueries({ queryKey: ['assistant-conversations'] })
      }
    })
  }
}
