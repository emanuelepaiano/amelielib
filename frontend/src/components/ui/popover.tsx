import { type ReactNode, useEffect, useRef } from 'react'

/**
 * Popover leggero (AM8): si ancorà al trigger e si chiude al click fuori
 * o con Escape. Riusabile per pannelli informativi senza dialog.
 */
export function Popover({
  open,
  onClose,
  content,
  trigger,
  label
}: {
  open: boolean
  onClose: () => void
  content: ReactNode
  trigger: ReactNode
  label?: string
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
          className="absolute bottom-full right-0 z-20 mb-1.5 w-max max-w-[280px] rounded-lg border border-line bg-card px-3 py-2 text-sm shadow-card"
        >
          {content}
        </div>
      )}
    </div>
  )
}
