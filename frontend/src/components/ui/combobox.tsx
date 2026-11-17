import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react'
import { cn } from '../../lib/cn'
import { useI18n } from '../../i18n'
import { IconX } from '../icons'

/** Numero massimo di risultati mostrati nel dropdown. */
const MAX_RESULTS = 10

export interface ComboboxProps<T> {
  items: T[]
  /** Elemento attualmente selezionato (null = nessuno). */
  selected: T | null
  onSelect: (item: T) => void
  onClear?: () => void
  /** Etichetta dell'elemento (usata nel dropdown e nell'input quando chiuso). */
  getOptionLabel: (item: T) => string
  /** True se l'elemento corrisponde alla query (già in minuscolo). */
  filterText: (item: T, query: string) => boolean
  placeholder?: string
  loading?: boolean
  /** Testo dello stato vuoto (default: `common.noResults` tradotto). */
  emptyText?: string
  className?: string
  /** aria-label dell'input. */
  'aria-label'?: string
}

/**
 * Selettore con ricerca: input filtrante + dropdown con i primi 10 risultati.
 * Funziona con mouse/touch (tap per aprire, tap su un'opzione per scegliere)
 * e da tastiera (↑/↓, Enter, Esc). Il filtro è locale sulla lista passata.
 */
export function Combobox<T>({
  items,
  selected,
  onSelect,
  onClear,
  getOptionLabel,
  filterText,
  placeholder,
  loading = false,
  emptyText,
  className,
  ...aria
}: ComboboxProps<T>) {
  const { t } = useI18n()
  const [open, setOpen] = useState(false)
  const [query, setQuery] = useState('')
  const [activeIndex, setActiveIndex] = useState(0)
  const rootRef = useRef<HTMLDivElement>(null)
  const listboxId = useId()

  const filtered = query ? items.filter(i => filterText(i, query.toLowerCase())) : items
  const visible = filtered.slice(0, MAX_RESULTS)
  const showLoading = loading && items.length === 0

  // Chiusura con click/tap fuori dal componente (pointerdown: robusto anche su touch).
  useEffect(() => {
    const onDown = (e: PointerEvent) => {
      if (rootRef.current && !rootRef.current.contains(e.target as Node)) setOpen(false)
    }
    document.addEventListener('pointerdown', onDown)
    return () => document.removeEventListener('pointerdown', onDown)
  }, [])

  const choose = (item: T) => {
    onSelect(item)
    setQuery('')
    setActiveIndex(0)
    setOpen(false)
  }

  const onKey = (e: KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault()
      if (!open) {
        setOpen(true)
        return
      }
      if (visible.length === 0) return
      const delta = e.key === 'ArrowDown' ? 1 : -1
      setActiveIndex(i => (i + delta + visible.length) % visible.length)
    } else if (e.key === 'Enter') {
      e.preventDefault()
      const item = visible[activeIndex]
      if (item !== undefined) choose(item)
    } else if (e.key === 'Escape') {
      // Non far chiudere anche il Dialog: qui si chiude solo il dropdown.
      e.stopPropagation()
      setQuery('')
      setOpen(false)
    }
  }

  const value = open ? query : selected ? getOptionLabel(selected) : ''

  return (
    <div ref={rootRef} className="relative">
      <input
        role="combobox"
        aria-expanded={open}
        aria-controls={listboxId}
        aria-activedescendant={open && visible.length ? `${listboxId}-${activeIndex}` : undefined}
        aria-autocomplete="list"
        className={cn(
          'w-full rounded-lg border border-line-strong bg-card px-2.5 py-2 pr-8 text-[13.5px] text-fg',
          'outline-none placeholder:text-faint',
          'focus:border-primary focus:ring-[3px] focus:ring-primary/15',
          className
        )}
        placeholder={placeholder}
        value={value}
        onChange={e => {
          setQuery(e.target.value)
          setActiveIndex(0)
          setOpen(true)
        }}
        onFocus={() => {
          setQuery('')
          setActiveIndex(0)
          setOpen(true)
        }}
        onKeyDown={onKey}
        {...aria}
      />
      {selected && !open ? (
        <button
          type="button"
          aria-label={t('common.clear')}
          className="absolute right-2 top-1/2 -translate-y-1/2 text-faint hover:text-fg"
          onClick={() => {
            onClear?.()
            setQuery('')
          }}
        >
          <IconX size={13} />
        </button>
      ) : null}
      {open ? (
        <ul
          id={listboxId}
          role="listbox"
          className={cn(
            'absolute left-0 right-0 top-[calc(100%+4px)] z-10 max-h-[240px] overflow-y-auto',
            'rounded-lg border border-line-strong bg-card py-1 shadow-modal-lg'
          )}
        >
          {showLoading ? (
            <li className="px-3 py-2 text-[13px] text-muted">{t('common.loading')}</li>
          ) : visible.length === 0 ? (
            <li className="px-3 py-2 text-[13px] text-muted">{emptyText ?? t('common.noResults')}</li>
          ) : (
            visible.map((item, i) => (
              <li
                key={i}
                id={`${listboxId}-${i}`}
                role="option"
                aria-selected={selected === item}
                className={cn(
                  'cursor-pointer px-3 py-1.5 text-[13px] text-fg',
                  i === activeIndex && 'bg-primary-soft'
                )}
                onPointerDown={e => e.preventDefault()}
                onClick={() => choose(item)}
              >
                {getOptionLabel(item)}
              </li>
            ))
          )}
        </ul>
      ) : null}
    </div>
  )
}
