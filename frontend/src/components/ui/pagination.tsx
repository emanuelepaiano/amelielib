import { cn } from '../../lib/cn'
import { useI18n } from '../../i18n'
import { Select } from './select'
import { PAGE_SIZES } from '../../hooks/use-page-size'

/**
 * Barra di paginazione allineata al mockup: "Mostrando x–y di z" a sinistra,
 * pager ‹ n/tot › a destra.
 * `page` e `pages` sono 1-based (per la visualizzazione); `onPage` riceve
 * l'indice 0-based (lo stato `page` delle pagine, coerente con l'API).
 * Se si passano `size`/`onSizeChange` mostra anche il selettore del numero di
 * righe per pagina (condiviso tra le tabelle, persistito in localStorage).
 */
export function Pagination({
  page,
  pages,
  from,
  to,
  total,
  onPage,
  size,
  sizes = PAGE_SIZES,
  onSizeChange
}: {
  page: number
  pages: number
  from: number
  to: number
  total: number
  onPage: (p: number) => void
  size?: number
  sizes?: number[]
  onSizeChange?: (n: number) => void
}) {
  const { t } = useI18n()
  const index = page - 1
  return (
    <div className="flex items-center justify-between gap-3 border-t border-line px-[18px] py-[14px]">
      <span className="text-[12.5px] text-muted">
        {t('common.showingRange', { from, to, total })}
      </span>
      <div className="flex items-center gap-2.5 text-[12.5px] text-muted">
        {size !== undefined && onSizeChange ? (
          <Select
            value={size}
            onChange={e => onSizeChange(Number(e.target.value))}
            aria-label={t('common.perPageAria')}
            className="h-[30px] w-[76px] px-2 py-0 text-[12.5px]"
          >
            {sizes.map(s => (
              <option key={s} value={s}>
                {s}
              </option>
            ))}
          </Select>
        ) : null}
        <PagerButton disabled={page <= 1} onClick={() => onPage(index - 1)} aria-label={t('common.pagePrev')}>
          ‹
        </PagerButton>
        <span className="font-semibold text-fg">
          {page}/{pages}
        </span>
        <PagerButton disabled={page >= pages} onClick={() => onPage(index + 1)} aria-label={t('common.pageNext')}>
          ›
        </PagerButton>
      </div>
    </div>
  )
}

function PagerButton({
  disabled,
  onClick,
  className,
  ...props
}: React.ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <button
      disabled={disabled}
      onClick={onClick}
      className={cn(
        'flex h-7 w-7 items-center justify-center rounded-[7px] border border-line-strong bg-card text-sm text-fg',
        'hover:bg-hover disabled:cursor-not-allowed disabled:opacity-40',
        className
      )}
      {...props}
    />
  )
}
