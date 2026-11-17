import type { InputHTMLAttributes } from 'react'
import { cn } from '../../lib/cn'

/** Input allineato al mockup (input/select: border, focus ring primario). */
export function Input({ className, ...props }: InputHTMLAttributes<HTMLInputElement>) {
  return (
    <input
      className={cn(
        'w-full rounded-lg border border-line-strong bg-card px-2.5 py-2 text-[13.5px] text-fg',
        'outline-none placeholder:text-faint',
        'focus:border-primary focus:ring-[3px] focus:ring-primary/15',
        className
      )}
      {...props}
    />
  )
}
