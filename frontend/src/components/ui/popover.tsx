import { type ReactNode, useEffect, useRef } from 'react'
import { cn } from '../../lib/cn'

/**
 * Popover leggero (AM8): si ancorà al trigger e si chiude al click fuori
 * o con Escape. Riusabile per pannelli informativi senza dialog.
 * UX1b: `direction` — 'up' (default, come AM8) oppure 'down' per i trigger
 * in alto (es. topbar), dove l'apertura verso l'alto uscirebbe dal viewport.
 */
export function Popover({
  open,
  onClose,
  content,
  trigger,
  label,
  direction = 'up'
}: {
  open: boolean
  onClose: () => void
  content: ReactNode
  trigger: ReactNode
  label?: string
  direction?: 'up' | 'down'
}) {
  const ref = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!open) return
    const onDown = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) onClose()
    }
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    document.addEventListener('mousedown', onDown)
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('mousedown', onDown)
      document.removeEventListener('keydown', onKey)
    }
  }, [open, onClose])

  return (
    <div className="relative inline-block" ref={ref}>
      {trigger}
      {open && (
        <div
          role="dialog"
          aria-label={label}
          className={cn(
            'absolute right-0 z-20 w-max max-w-[280px] rounded-lg border border-line bg-card px-3 py-2 text-sm shadow-card',
            direction === 'up' ? 'bottom-full mb-1.5' : 'top-full mt-1.5'
          )}
        >
          {content}
        </div>
      )}
    </div>
  )
}
