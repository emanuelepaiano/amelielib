import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useI18n } from '../i18n'
import { useToast } from '../lib/toast'
import { getSession } from '../lib/auth'
import { useAssistantStream } from '../hooks/use-assistant-stream'
import { Badge } from '../components/ui/badge'
import { Button } from '../components/ui/button'
import { Textarea } from '../components/ui/textarea'
import { IconChat } from '../components/icons'

/** Messaggio della conversazione: `actions` = nomi dei tool eseguiti dall'assistente. */
interface ChatMsg {
  id: number
  role: 'user' | 'assistant'
  content: string
  actions?: string[]
}

/**
 * AG3 (TAG3.2) + ST2 (TST2.2): pagina **Assistente AI** — chat con il
 * provider LLM configurato nelle impostazioni avanzate (compatibile
 * OpenAI). L'assistente può chiamare i tool della libreria (libri,
 * iscritti, prestiti, posizioni) via function calling; la risposta include
 * i nomi dei tool eseguiti. ST2: la risposta arriva in streaming (SSE) e
 * viene mostrata token per token (effetto macchina da scrivere); i badge
 * delle azioni appaiono man mano che i tool vengono eseguiti. Senza provider
 * configurato l'API risponde 503 → banner informativo (con link alle
 * impostazioni per gli Administrator).
 */
export function AssistantPage() {
  const { t } = useI18n()
  const { toast } = useToast()
  const stream = useAssistantStream()
  const session = getSession()
  const navigate = useNavigate()

  const [messages, setMessages] = useState<ChatMsg[]>([])
  const [input, setInput] = useState('')
  const [conversationId, setConversationId] = useState<string | null>(null)
  const [notConfigured, setNotConfigured] = useState(false)
  const nextId = useRef(1)
  const bottomRef = useRef<HTMLDivElement>(null)

  const busy = stream.streaming
  const last = messages[messages.length - 1]
  // "Sto pensando…" finché il flusso è aperto e non è ancora arrivato testo
  const thinking = busy && last?.role === 'assistant' && last.content === ''

  // Auto-scroll all'ultimo messaggio (jsdom non implementa scrollIntoView)
  useEffect(() => {
    bottomRef.current?.scrollIntoView?.({ behavior: 'smooth' })
  }, [messages, busy])

  function send() {
    const text = input.trim()
    if (!text || busy) return
    setInput('')
    const userId = nextId.current++
    const assistantId = nextId.current++
    // Il messaggio assistente nasce vuoto e cresce con gli eventi `token`
    setMessages(prev => [
      ...prev,
      { id: userId, role: 'user', content: text },
      { id: assistantId, role: 'assistant', content: '' }
    ])
    stream.send(text, conversationId, {
      onToken: chunk =>
        setMessages(prev => prev.map(m => (m.id === assistantId ? { ...m, content: m.content + chunk } : m))),
      onAction: tool =>
        setMessages(prev =>
          prev.map(m => (m.id === assistantId ? { ...m, actions: [...(m.actions ?? []), tool] } : m))
        ),
      onDone: (convId, actions) => {
        setConversationId(convId)
        setNotConfigured(false)
        // la lista finale dei tool arriva dall'API (autoritativa)
        setMessages(prev => prev.map(m => (m.id === assistantId ? { ...m, actions } : m)))
      },
      onError: (status, message) => {
        if (status === 503) {
          // Nessun provider LLM configurato: banner, non toast
          setNotConfigured(true)
          setMessages(prev => prev.filter(m => m.id !== assistantId))
        } else {
          toast(t('common.error'), message || t('common.unexpected'), 'error')
          // rimuove il bubble vuoto (o lo mantiene se ha già ricevuto testo)
          setMessages(prev => prev.filter(m => m.id !== assistantId || m.content !== ''))
        }
      }
    })
  }

  function newChat() {
    setMessages([])
    setConversationId(null)
    setNotConfigured(false)
  }

  return (
    <div className="flex h-full flex-col overflow-hidden rounded-card border border-line bg-card shadow-card">
      {/* Header: titolo + nuova conversazione */}
      <div className="flex items-center justify-between border-b border-line px-4 py-2.5">
        <div className="flex items-center gap-2">
          <IconChat className="text-primary" />
          <h2 className="text-[13.5px] font-semibold">{t('assistant.title')}</h2>
        </div>
        <Button variant="ghost" size="sm" disabled={busy} onClick={newChat}>
          {t('assistant.newChat')}
        </Button>
      </div>

      {/* Messaggi */}
      <div className="flex-1 space-y-3 overflow-y-auto px-4 py-3">
        {notConfigured && (
          <div className="rounded-lg border border-line bg-muted px-3.5 py-3">
            <p className="text-[13px] font-semibold">{t('assistant.notConfigured')}</p>
            <p className="mt-1 text-[12.5px] text-muted">{t('assistant.notConfiguredMsg')}</p>
            {session?.role === 'ADMIN' && (
              <Button variant="outline" size="sm" className="mt-2" onClick={() => navigate('/impostazioni')}>
                {t('assistant.goSettings')}
              </Button>
            )}
          </div>
        )}
        {messages.length === 0 && !notConfigured && (
          <p className="px-1 py-2 text-[13px] text-muted">{t('assistant.empty')}</p>
        )}
        {messages.map(m => (
          <div key={m.id} className={m.role === 'user' ? 'flex justify-end' : 'flex justify-start'}>
            <div
              className={
                m.role === 'user'
                  ? 'max-w-[85%] rounded-xl rounded-br-sm bg-primary px-3.5 py-2 text-[13.5px] text-white'
                  : 'max-w-[85%] rounded-xl rounded-bl-sm border border-line bg-background px-3.5 py-2 text-[13.5px]'
              }
            >
              {m.content !== '' && <p className="whitespace-pre-wrap">{m.content}</p>}
              {m.actions && m.actions.length > 0 && (
                <div className="mt-2 flex flex-wrap items-center gap-1.5 border-t border-line pt-2">
                  <span className="text-[11.5px] text-muted">{t('assistant.actions')}</span>
                  {m.actions.map(a => (
                    <Badge key={a} variant="blue">
                      {a}
                    </Badge>
                  ))}
                </div>
              )}
            </div>
          </div>
        ))}
        {thinking && (
          <div className="flex items-center gap-2 px-1 py-1 text-[12.5px] text-muted">
            <IconChat className="text-primary" />
            {t('assistant.thinking')}
          </div>
        )}
        <div ref={bottomRef} />
      </div>

      {/* Input: Enter invia, Shift+Enter a capo; disabilitato durante lo streaming */}
      <div className="border-t border-line p-3">
        <div className="flex items-end gap-2">
          <Textarea
            rows={2}
            value={input}
            disabled={busy}
            placeholder={t('assistant.placeholder')}
            aria-label={t('assistant.placeholder')}
            onChange={e => setInput(e.target.value)}
            onKeyDown={e => {
              if (e.key === 'Enter' && !e.shiftKey) {
                e.preventDefault()
                send()
              }
            }}
          />
          <Button disabled={!input.trim() || busy} onClick={send}>
            {t('assistant.send')}
          </Button>
        </div>
      </div>
    </div>
  )
}
