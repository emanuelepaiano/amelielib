import { useCallback, useRef, useState } from 'react'
import { onUnauthorized } from '../lib/api'
import { getSession } from '../lib/auth'
import { getStoredLang, translate } from '../i18n'

/** ST2 (TST2.1): callback per gli eventi SSE dello streaming assistente. */
export interface AssistantStreamCallbacks {
  /** Chunk della risposta dell'assistente (in ordine). */
  onToken: (text: string) => void
  /** Tool eseguito dall'assistente (prima della risposta che ne usa il risultato). */
  onAction: (tool: string) => void
  /** Fine turno: conversationId finale + lista dei tool eseguiti. */
  onDone: (conversationId: string, actions: string[]) => void
  /** Fallimento: status 503/502/504 (evento `error` a metà flusso) o 0 (rete). */
  onError: (status: number, message: string) => void
}

/** Un blocco SSE: righe `event: <name>` e `data: <json>`. */
function parseEvent(block: string): { name: string; data: string } | null {
  let name = 'message'
  const data: string[] = []
  for (const line of block.split('\n')) {
    if (line.startsWith('event:')) name = line.slice(6).trim()
    else if (line.startsWith('data:')) data.push(line.slice(5).trim())
  }
  if (data.length === 0) return null
  return { name, data: data.join('\n') }
}

/**
 * ST2 (TST2.1): `useAssistantStream` — POST /api/assistant/chat/stream (SSE).
 * EventSource non può fare POST, quindi `fetch` + `ReadableStream`: il corpo
 * della risposta è letto chunk per chunk e le righe SSE (`event:`/`data:`)
 * sono parseate in callback `onToken`/`onAction`/`onDone`/`onError`.
 * - Fallimenti **prima** dello stream (HTTP non-2xx, es. 503 nessun provider):
 *   `onError` con lo status HTTP e il `message` del body JSON d'errore.
 * - Fallimenti **a metà** flusso: evento SSE `error` → `onError(status, message)`.
 * - 401 → sessione rimossa e redirect a `#/login` (FE9, come `api()`).
 * - `streaming` = true mentre il flusso è aperto (per disabilitare l'input).
 */
export function useAssistantStream() {
  const [streaming, setStreaming] = useState(false)
  const abortRef = useRef<AbortController | null>(null)

  const send = useCallback(
    (message: string, conversationId: string | null, cb: AssistantStreamCallbacks, attachmentIds?: string[]) => {
      const controller = new AbortController()
      abortRef.current = controller
      setStreaming(true)

      const body: Record<string, unknown> = { message }
      if (conversationId) body.conversationId = conversationId
      // AG8 (TAG8.3): allegati del turno (id già caricati nella conversazione)
      if (attachmentIds && attachmentIds.length > 0) body.attachmentIds = attachmentIds

      void (async () => {
        let res: Response
        try {
          const session = getSession()
          res = await fetch('/api/assistant/chat/stream', {
            method: 'POST',
            headers: {
              'Content-Type': 'application/json',
              ...(session ? { Authorization: `Bearer ${session.token}` } : {})
            },
            body: JSON.stringify(body),
            signal: controller.signal
          })
        } catch {
          setStreaming(false)
          cb.onError(0, translate(getStoredLang(), 'api.unreachable'))
          return
        }

        // Fallimento prima dello stream: errore JSON standard (es. 503)
        if (!res.ok) {
          setStreaming(false)
          if (res.status === 401) onUnauthorized('/api/assistant/chat/stream')
          let message: string | undefined
          try {
            const parsed = (await res.json()) as { message?: unknown } | null
            if (parsed && typeof parsed.message === 'string') message = parsed.message
          } catch {
            message = undefined
          }
          cb.onError(res.status, message ?? translate(getStoredLang(), 'api.errorStatus', { status: res.status }))
          return
        }

        const reader = res.body?.getReader()
        if (!reader) {
          setStreaming(false)
          cb.onError(0, translate(getStoredLang(), 'api.unreachable'))
          return
        }

        const decoder = new TextDecoder()
        let buffer = ''
        let completed = false
        const dispatch = (block: string): void => {
          const ev = parseEvent(block)
          if (!ev) return
          let payload: Record<string, unknown>
          try {
            payload = JSON.parse(ev.data)
          } catch {
            return // chunk non-JSON: ignora (il server chiude con done/error)
          }
          switch (ev.name) {
            case 'token':
              if (typeof payload.text === 'string') cb.onToken(payload.text)
              break
            case 'action':
              if (typeof payload.tool === 'string') cb.onAction(payload.tool)
              break
            case 'done':
              completed = true
              cb.onDone(
                typeof payload.conversationId === 'string' ? payload.conversationId : '',
                Array.isArray(payload.actions) ? payload.actions.map(String) : []
              )
              break
            case 'error':
              completed = true
              cb.onError(Number(payload.status ?? 500), typeof payload.message === 'string' ? payload.message : '')
              break
          }
        }

        try {
          for (;;) {
            const { done, value } = await reader.read()
            if (done) break
            buffer += decoder.decode(value, { stream: true })
            let sep: number
            while ((sep = buffer.indexOf('\n\n')) !== -1) {
              const block = buffer.slice(0, sep)
              buffer = buffer.slice(sep + 2)
              dispatch(block)
            }
          }
          // flush: l'ultimo evento può arrivare senza la riga vuota finale
          if (buffer.trim() !== '') dispatch(buffer)
          // stream chiuso senza done/error (es. connessione interrotta)
          if (!completed) cb.onError(0, translate(getStoredLang(), 'api.unreachable'))
        } catch (e) {
          if (!(e instanceof Error && e.name === 'AbortError')) {
            cb.onError(0, translate(getStoredLang(), 'api.unreachable'))
          }
        } finally {
          setStreaming(false)
        }
      })()
    },
    []
  )

  /** Interrompe il flusso in corso (AbortController). */
  const cancel = useCallback(() => {
    abortRef.current?.abort()
  }, [])

  return { streaming, send, cancel }
}
