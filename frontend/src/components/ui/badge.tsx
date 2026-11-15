import type { ReactNode } from 'react'
import { cn } from '../../lib/cn'

export type BadgeVariant = 'green' | 'amber' | 'red' | 'slate' | 'blue'

const variants: Record<BadgeVariant, string> = {
  green: 'bg-b-green-bg text-b-green-fg',
  amber: 'bg-b-amber-bg text-b-amber-fg',
  red: 'bg-b-red-bg text-b-red-fg',
  slate: 'bg-b-slate-bg text-b-slate-fg',
  blue: 'bg-b-blue-bg text-b-blue-fg'
}

/** Badge pill con pallino, allineato al mockup (.badge .b-*). */
export function Badge({
  variant = 'slate',
  className,
  children
}: {
  variant?: BadgeVariant
  className?: string
  children: ReactNode
}) {
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-semibold',
        variants[variant],
        className
      )}
    >
      <span className="h-1.5 w-1.5 rounded-full bg-current" />
      {children}
    </span>
  )
}
