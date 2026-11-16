import { useEffect, useRef, type ReactNode } from 'react'
import { cn } from '../../lib/cn'
import { useI18n } from '../../i18n'
import { Button } from './button'
import { IconX } from '../icons'

/**
 * Dialog/Modal allineato al mockup: overlay scuro, card 480px con animazione
 * "pop", chiusura con ESC o click sull'overlay. Variante `danger` per le
 * conferme di eliminazione.
 */
export function Dialog({
  open,
  onClose,
  danger = false,
  children
}: {
  open: boolean
  onClose: () => void
  danger?: boolean
  children: ReactNode
}) {
  const ref = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!open) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', onKey)
    // Focus sul primo campo, come nel mockup
    const first = ref.current?.querySelector<HTMLElement>('input:not([type=hidden]), select')
    first?.focus()
    return () => document.removeEventListener('keydown', onKey)
  }, [open, onClose])

  if (!open) return null

  return (
    <div
      role="dialog"
      aria-modal="true"
      onMouseDown={e => {
        if (e.target === e.currentTarget) onClose()
      }}
      className="fixed inset-0 z-50 flex items-start justify-center bg-[rgb(15_23_42/.45)] px-4 pt-[9vh]"
    >
      <div
        ref={ref}
        className={cn(
          'modal-pop max-h-[88vh] w-[480px] max-w-full overflow-y-auto rounded-modal border border-line bg-card shadow-modal-lg'
        )}
      >
        {children}
      </div>
    </div>
  )
}

export function DialogHead({
  title,
  danger = false,
  onClose
}: {
  title: string
  danger?: boolean
  onClose: () => void
}) {
  const { t } = useI18n()
  return (
    <div
      className={cn(
        'flex items-center justify-between border-b border-line px-5 py-4',
        danger && 'border-danger-border bg-danger-soft'
      )}
    >
      <h3 className="text-[15px] font-bold">{title}</h3>
      <Button variant="ghost" onClick={onClose} aria-label={t('common.close')}>
        <IconX size={15} />
      </Button>
    </div>
  )
}

export function DialogBody({ children }: { children: ReactNode }) {
  return <div className="px-5 py-[18px]">{children}</div>
}

export function DialogFoot({ children }: { children: ReactNode }) {
  return (
    <div className="flex justify-end gap-2.5 border-t border-line px-5 py-3.5">{children}</div>
  )
}

/** Campo etichettato del form (label + contenuto + hint). */
export function Field({
  label,
  required = false,
  hint,
  children
}: {
  label: string
  required?: boolean
  hint?: ReactNode
  children: ReactNode
}) {
  return (
    <div className="mb-3.5">
      <label className="mb-[5px] block text-[12.5px] font-semibold text-fg">
        {label} {required && <span className="text-danger">*</span>}
      </label>
      {children}
      {hint ? <div className="mt-1 text-[11.5px] text-muted">{hint}</div> : null}
    </div>
  )
}

/** Due campi affiancati (una colonna su mobile). */
export function FieldRow({ children }: { children: ReactNode }) {
  return <div className="grid grid-cols-1 gap-3 min-[481px]:grid-cols-2">{children}</div>
}

/** Riga checkbox (es. "Iscritto attivo"). */
export function CheckboxRow({
  checked,
  onChange,
  label
}: {
  checked: boolean
  onChange: (v: boolean) => void
  label: string
}) {
  return (
    <label className="mb-3.5 flex cursor-pointer items-center gap-2 text-[13.5px]">
      <input
        type="checkbox"
        checked={checked}
        onChange={e => onChange(e.target.checked)}
        className="h-4 w-4 accent-primary"
      />
      {label}
    </label>
  )
}
