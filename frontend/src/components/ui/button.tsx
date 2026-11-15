import type { ButtonHTMLAttributes } from 'react'
import { cn } from '../../lib/cn'

type Variant = 'primary' | 'outline' | 'danger' | 'ghost'
type Size = 'md' | 'sm'

const variants: Record<Variant, string> = {
  primary: 'bg-primary text-white hover:bg-primary-hover',
  outline: 'border border-line-strong bg-card text-fg hover:border-faint hover:bg-hover',
  danger: 'bg-danger text-white hover:bg-[#b91c1c]',
  ghost: 'bg-transparent px-1.5 py-1.5 text-muted hover:bg-hover hover:text-fg'
}

/** Pulsante allineato al mockup (.btn / .btn-primary / .btn-outline / .btn-danger / .btn-ghost). */
export function Button({
  variant = 'primary',
  size = 'md',
  className,
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: Variant; size?: Size }) {
  return (
    <button
      className={cn(
        'inline-flex cursor-pointer items-center gap-[7px] rounded-lg text-[13.5px] font-semibold transition-colors',
        'disabled:cursor-not-allowed disabled:opacity-50',
        size === 'md' ? 'px-3.5 py-2' : 'rounded-[7px] px-2.5 py-[5px] text-[12.5px]',
        variants[variant],
        className
      )}
      {...props}
    />
  )
}
