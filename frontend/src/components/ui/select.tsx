import type { SelectHTMLAttributes } from 'react'
import { cn } from '../../lib/cn'

/** Select nativo allineato al mockup (stesso stile degli input). */
export function Select({ className, ...props }: SelectHTMLAttributes<HTMLSelectElement>) {
  return (
    <select
      className={cn(
        'rounded-lg border border-line-strong bg-card px-2.5 py-2 pr-7 text-[13.5px] text-fg',
        'outline-none focus:border-primary focus:ring-[3px] focus:ring-primary/15',
        className
      )}
      {...props}
    />
  )
}
