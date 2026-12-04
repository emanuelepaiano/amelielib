import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react'
import { cn } from '../lib/cn'
import { useI18n } from '../i18n'
import { useToast } from '../lib/toast'
import { IconX } from './icons'
import type { Tag } from '../hooks/use-tags'

/** Lunghezza massima del nome di un tag (coerente con l'API). */
export const TAG_NAME_MAX = 50

/** Numero massimo di suggerimenti mostrati nel dropdown. */
const MAX_SUGGESTIONS = 10

export interface TagChipsProps {
  /** Nomi dei tag selezionati (normalizzati in minuscolo). */
  value: string[]
  onChange: (names: string[]) => void
  /** Tag esistenti (per i suggerimenti e per evitare la ricreazione). */
  existing: Tag[]
  /** Crea un nuovo tag (lancia un errore se l'API risponde con un errore). */
  onCreate: (name: string) => Promise<void>
  placeholder?: string
  /** Testo dello stato vuoto del dropdown (default: `common.noResults` tradotto). */
  emptyText?: string
  loading?: boolean
  className?: string
  /** aria-label dell'input. */
  'aria-label'?: string
}

/**
 * AM15: campo tag a chip per il form libro.
 * Digita un nome e premi Invio (o clicca un suggerimento) per aggiungere un tag:
 * se non esiste viene creato via `POST /api/tags`. Backspace a input vuoto
 * rimuove l'ultimo chip.
 */
export function TagChips({
  value,
  onChange,
  existing,
  onCreate,
  placeholder,
  emptyText,
  loading = false,
  className,
  ...aria
}: TagChipsProps) {
  const { t } = useI18n()
  const { toast } = useToast()
  const [query, setQuery] = useState('')
  const [open, setOpen] = useState(false)
  const [activeIndex, setActiveIndex] = useState(0)
  const [adding, setAdding] = useState(false)
  const rootRef = useRef<HTMLDivElement>(null)
  const listboxId = useId()

  const normalizedQuery = query.trim().toLowerCase()
  const suggestions = normalizedQuery
    ? existing
        .filter(tag => (tag.name ?? '').toLowerCase().includes(normalizedQuery))
        .filter(tag => !value.includes(tag.name ?? ''))
        .slice(0, MAX_SUGGESTIONS)
    : []
  const showLoading = loading && existing.length === 0

  // Chiusura con click/tap fuori dal componente (pointerdown: robusto anche su touch).
  useEffect(() => {
    const onDown = (e: PointerEvent) => {
      if (rootRef.current && !rootRef.current.contains(e.target as Node)) setOpen(false)
    }
    document.addEventListener('pointerdown', onDown)
    return () => document.removeEventListener('pointerdown', onDown)
  }, [])

  const add = async (raw: string) => {
    const name = raw.trim().toLowerCase()
    if (!name || adding) return
    if (name.length > TAG_NAME_MAX) {
      toast(t('common.error'), t('books.fTagTooLong'), 'error')
      return
    }
    if (value.includes(name)) {
      setQuery('')
      return
    }
    const exists = existing.some(tag => (tag.name ?? '').toLowerCase() === name)
    if (!exists) {
      setAdding(true)
      try {
        await onCreate(name)
      } catch (e) {
        toast(t('common.error'), e instanceof Error ? e.message : t('common.unexpected'), 'error')
        setAdding(false)
        return
      } finally {
        setAdding(false)
      }
    }
    onChange([...value, name])
    setQuery('')
    setActiveIndex(0)
  }

  const remove = (name: string) => onChange(value.filter(v => v !== name))

  const onKey = (e: KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault()
      if (!open) {
        setOpen(true)
        return
      }
      if (suggestions.length === 0) return
      const delta = e.key === 'ArrowDown' ? 1 : -1
      setActiveIndex(i => (i + delta + suggestions.length) % suggestions.length)
    } else if (e.key === 'Enter') {
      e.preventDefault()
      if (query.trim()) {
        void add(query)
      } else if (open && suggestions[activeIndex]) {
        void add(suggestions[activeIndex]!.name ?? '')
      }
    } else if (e.key === 'Backspace' && !query && value.length > 0) {
      remove(value[value.length - 1]!)
    } else if (e.key === 'Escape') {
      // Non far chiudere anche il Dialog: qui si chiude solo il dropdown.
      e.stopPropagation()
      setQuery('')
      setOpen(false)
    }
  }

  return (
    <div ref={rootRef} className="relative">
      <div
        className={cn(
          'flex min-h-[38px] flex-wrap items-center gap-1.5 rounded-lg border border-line-strong bg-card px-2 py-1.5',
          'focus-within:border-primary focus-within:ring-[3px] focus-within:ring-primary/15',
          className
        )}
      >
        {value.map(name => (
          <span
            key={name}
            className="inline-flex items-center gap-1 rounded-full bg-primary-soft px-2 py-0.5 text-xs font-semibold text-primary"
          >
            {name}
            <button
              type="button"
              aria-label={t('books.tagRemove')}
              className="text-primary/70 hover:text-primary"
              onClick={() => remove(name)}
            >
              <IconX size={12} />
            </button>
          </span>
        ))}
        <input
          role="combobox"
          aria-expanded={open}
          aria-controls={listboxId}
          aria-activedescendant={open && suggestions.length ? `${listboxId}-${activeIndex}` : undefined}
          aria-autocomplete="list"
          className="min-w-[120px] flex-1 bg-transparent py-0.5 text-[13.5px] text-fg outline-none placeholder:text-faint"
          placeholder={placeholder}
          value={query}
          disabled={adding}
          onChange={e => {
            setQuery(e.target.value)
            setActiveIndex(0)
            setOpen(true)
          }}
          onFocus={() => {
            setActiveIndex(0)
            setOpen(true)
          }}
          onKeyDown={onKey}
          {...aria}
        />
      </div>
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
          ) : suggestions.length === 0 ? (
            <li className="px-3 py-2 text-[13px] text-muted">{emptyText ?? t('common.noResults')}</li>
          ) : (
            suggestions.map((tag, i) => (
              <li
                key={tag.id ?? tag.name}
                id={`${listboxId}-${i}`}
                role="option"
                aria-selected={false}
                className={cn(
                  'cursor-pointer px-3 py-1.5 text-[13px] text-fg',
                  i === activeIndex && 'bg-primary-soft'
                )}
                onPointerDown={e => e.preventDefault()}
                onClick={() => void add(tag.name ?? '')}
              >
                {tag.name}
              </li>
            ))
          )}
        </ul>
      ) : null}
    </div>
  )
}
