import { cn } from '../lib/cn'

/**
 * AV1: avatar utente — mostra l'immagine se presente, altrimenti l'iniziale
 * del nome (come prima). Le dimensioni si passano via `className`
 * (es. `h-8 w-8 text-[13px]` o `h-14 w-14 text-lg`).
 */
export function Avatar({
  src,
  name,
  className
}: {
  src?: string | null
  name?: string
  className?: string
}) {
  if (src) {
    return <img src={src} alt="" className={cn('rounded-full object-cover', className)} />
  }
  const initial = (name ?? '').charAt(0).toUpperCase() || '?'
  return (
    <div
      className={cn(
        'flex items-center justify-center rounded-full bg-primary-soft font-bold text-primary-hover',
        className
      )}
    >
      {initial}
    </div>
  )
}
