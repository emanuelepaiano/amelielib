import type { HTMLAttributes, TdHTMLAttributes, ThHTMLAttributes } from 'react'
import { cn } from '../../lib/cn'

/**
 * Primitivi di tabella allineati al mockup: header maiuscolo con sfondo,
 * righe con hover, bordo inferiore (assente sull'ultima riga).
 */
export function Table({ className, ...props }: HTMLAttributes<HTMLTableElement>) {
  return <table className={cn('w-full border-collapse', className)} {...props} />
}

export function THead(props: HTMLAttributes<HTMLTableSectionElement>) {
  return <thead {...props} />
}

export function TBody(props: HTMLAttributes<HTMLTableSectionElement>) {
  return <tbody {...props} />
}

export function Tr({ className, ...props }: HTMLAttributes<HTMLTableRowElement>) {
  return <tr className={cn('group hover:bg-row-hover', className)} {...props} />
}

export function Th({ className, ...props }: ThHTMLAttributes<HTMLTableCellElement>) {
  return (
    <th
      className={cn(
        'border-b border-line bg-thead px-4 py-2.5 text-left text-[11.5px] font-semibold uppercase tracking-[0.05em] text-muted',
        className
      )}
      {...props}
    />
  )
}

export function Td({ className, ...props }: TdHTMLAttributes<HTMLTableCellElement>) {
  return (
    <td
      className={cn('border-b border-line px-4 py-3 text-[13.5px] group-last:border-b-0', className)}
      {...props}
    />
  )
}

/** Stato vuoto della tabella. */
export function EmptyRow({ message }: { message: string }) {
  return (
    <tr>
      <td colSpan={99} className="px-4 py-8 text-center text-[13px] text-muted">
        {message}
      </td>
    </tr>
  )
}
