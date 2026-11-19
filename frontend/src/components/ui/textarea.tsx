import type { TextareaHTMLAttributes } from 'react'
import { cn } from '../../lib/cn'

/** Textarea allineata a Input/Select (border, focus ring primario). */
export function Textarea({ className, ...props }: TextareaHTMLAttributes<HTMLTextAreaElement>) {
  return (
    <textarea
      className={cn(
        'w-full rounded-lg border border-line-strong bg-card px-2.5 py-2 text-[13.5px] text-fg',
        'outline-none placeholder:text-faint resize-y',
        'focus:border-primary focus:ring-[3px] focus:ring-primary/15',
        className
      )}
      {...props}
    />
  )
}
