import { cn } from '../../lib/cn'
import { useI18n } from '../../i18n'
import { Th } from './table'

/** Direzione dell'ordinamento attivo (parametro `sort` dell'API). */
export type SortDir = 'asc' | 'desc'

/** Stato di ordinamento corrente di una tabella (null = nessun ordine). */
export interface SortState {
  field: string
  dir: SortDir
}

/**
 * FE6 (TFE6.2): intestazione di colonna cliccabile.
 * Ciclo asc → desc → nessuno; indicatore visivo ↑/↓ e `aria-sort` per l'accessibilità.
 */
export function SortableTh({
  label,
  field,
  sort,
  onSort,
  className
}: {
  label: string
  field: string
  sort: SortState | null
  onSort: (field: string) => void
  className?: string
}) {
  const { t } = useI18n()
  const active = sort?.field === field
  return (
    <Th
      className={cn('select-none', className)}
      aria-sort={active ? (sort!.dir === 'asc' ? 'ascending' : 'descending') : 'none'}
    >
      <button
        type="button"
        onClick={() => onSort(field)}
        className={cn(
          'inline-flex cursor-pointer items-center gap-1 uppercase tracking-[0.05em]',
          active ? 'text-fg' : 'text-muted hover:text-fg'
        )}
        title={active ? t('common.sortActiveHint', { label: label.toLowerCase() }) : t('common.sortHint', { label: label.toLowerCase() })}
      >
        {label}
        <span className={cn('text-[11px] leading-none', active ? 'text-primary' : 'text-faint')} aria-hidden>
          {active ? (sort!.dir === 'asc' ? '↑' : '↓') : '↕'}
        </span>
      </button>
    </Th>
  )
}
