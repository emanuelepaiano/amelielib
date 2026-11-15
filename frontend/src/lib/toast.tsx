import {
  createContext,
  useCallback,
  useContext,
  useRef,
  useState,
  type ReactNode
} from 'react'
import { cn } from './cn'
import { IconAlert, IconCheck } from '../components/icons'

export type ToastType = 'success' | 'error'

interface ToastItem {
  id: number
  title: string
  message?: string
  type: ToastType
  leaving?: boolean
}

interface ToastContextValue {
  toast: (title: string, message?: string, type?: ToastType) => void
}

const ToastContext = createContext<ToastContextValue>({ toast: () => {} })

/**
 * Toast allineati al mockup: stack in basso a destra, bordo sinistro colorato,
 * auto-dismiss ~3,8 s. `toast()` è esposto via contesto a tutta l'app.
 */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [items, setItems] = useState<ToastItem[]>([])
  const nextId = useRef(1)

  const dismiss = useCallback((id: number) => {
    setItems(prev => prev.map(t => (t.id === id ? { ...t, leaving: true } : t)))
    setTimeout(() => setItems(prev => prev.filter(t => t.id !== id)), 320)
  }, [])

  const toast = useCallback(
    (title: string, message?: string, type: ToastType = 'success') => {
      const id = nextId.current++
      setItems(prev => [...prev, { id, title, message, type }])
      setTimeout(() => dismiss(id), 3800)
    },
    [dismiss]
  )

  return (
    <ToastContext.Provider value={{ toast }}>
      {children}
      <div
        aria-live="polite"
        className="fixed right-5 bottom-5 z-[100] flex max-w-[380px] flex-col gap-2.5"
      >
        {items.map(t => (
          <div
            key={t.id}
            role="status"
            className={cn(
              'toast-in flex items-start gap-2.5 rounded-[10px] border border-line bg-card px-3.5 py-3 text-[13px] shadow-modal-lg',
              t.type === 'success' ? 'border-l-4 border-l-[#16a34a]' : 'border-l-4 border-l-danger',
              t.leaving && 'toast-out opacity-0'
            )}
          >
            <span
              className={cn(
                'mt-px shrink-0',
                t.type === 'success' ? 'text-[#16a34a]' : 'text-danger'
              )}
            >
              {t.type === 'success' ? <IconCheck size={15} /> : <IconAlert size={15} />}
            </span>
            <div>
              <div className="font-bold">{t.title}</div>
              {t.message ? <div className="text-muted">{t.message}</div> : null}
            </div>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  )
}

export function useToast() {
  return useContext(ToastContext)
}
