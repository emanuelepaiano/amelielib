import { useMutation } from '@tanstack/react-query'
import { api } from '../lib/api'
import type { components } from '../client/types'

/** AG3 (TAG3.1): tipi generati da /v3/api-docs (niente tipi mantenuti a mano). */
export type AssistantReq = components['schemas']['AssistantRequest']
export type AssistantResp = components['schemas']['AssistantResponse']

/**
 * AG3 (TAG3.2): POST /api/assistant/chat — chat con l'assistente AI
 * (tutti i ruoli autenticati). 503 se nessun provider LLM è configurato,
 * 502 se il provider risponde in errore, 504 se la risposta supera i 60 s.
 */
export function useAssistantChat() {
  return useMutation({
    mutationFn: (req: AssistantReq) =>
      api<AssistantResp>('/api/assistant/chat', { method: 'POST', body: JSON.stringify(req) })
  })
}
