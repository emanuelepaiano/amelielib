import { useBooks, useBooksTotal } from '../hooks/use-books'
import { useLoans } from '../hooks/use-loans'
import { fmtDate } from '../lib/format'
import { useI18n } from '../i18n'
import { Badge } from '../components/ui/badge'
import { EmptyRow, Table, TBody, Td, Th, THead, Tr } from '../components/ui/table'
import { IconAlert } from '../components/icons'

/**
 * Dashboard: contatori (libri in catalogo, disponibili, prestiti in corso,
 * scaduti) + prestiti recenti + scadenze aperte. Tutti i dati derivano dagli
 * endpoint di filtro esistenti (nessun endpoint nuovo).
 * FE10: tutte le stringhe per l'utente vengono dai dizionari i18n (it/en).
 */
export function DashboardPage() {
  const { t, lang } = useI18n()
  const booksTotal = useBooksTotal()
  const available = useBooks({ status: 'AVAILABLE', page: 0, size: 1 })
  const loans = useLoans({ page: 0, size: 200 })

  const allLoans = loans.data?.content ?? []
  const totalBooks = booksTotal.data?.totalElements ?? 0
  const availableBooks = available.data?.totalElements ?? 0
  const pending = allLoans.filter(l => l.status === 'PENDING').length
  const overdueList = allLoans.filter(l => l.overdue)

  const recent = [...allLoans]
    .sort((a, b) => {
      const ca = a.checkoutDate ?? ''
      const cb = b.checkoutDate ?? ''
      if (ca !== cb) return ca < cb ? 1 : -1
      return (b.id ?? 0) - (a.id ?? 0)
    })
    .slice(0, 5)

  return (
    <>
      <div className="mb-5 grid grid-cols-2 gap-4 wide:grid-cols-4">
        <StatCard dot="#2563eb" label={t('dashboard.booksInCatalog')} value={totalBooks} delta={t('dashboard.booksInCatalogDelta')} />
        <StatCard dot="#16a34a" label={t('dashboard.available')} value={availableBooks} delta={t('dashboard.availableDelta')} />
        <StatCard dot="#d97706" label={t('dashboard.activeLoans')} value={pending} delta={t('dashboard.activeLoansDelta')} />
        <StatCard
          dot="#dc2626"
          label={t('dashboard.overdue')}
          value={overdueList.length}
          delta={t('dashboard.overdueDelta')}
          danger={overdueList.length > 0}
        />
      </div>

      <div className="grid grid-cols-1 gap-5 wide:grid-cols-[1.4fr_1fr]">
        <div className="rounded-card border border-line bg-card shadow-card">
          <div className="flex items-center justify-between gap-3 border-b border-line px-[18px] py-3.5">
            <h2 className="text-[14.5px] font-semibold">{t('dashboard.recentLoans')}</h2>
            <span className="text-[12.5px] text-muted">{t('dashboard.recentLoansSub')}</span>
          </div>
          <Table>
            <THead>
              <Tr>
                <Th>{t('dashboard.thBook')}</Th>
                <Th className="hidden mob:table-cell">{t('dashboard.thMember')}</Th>
                <Th className="hidden mob:table-cell">{t('dashboard.thCheckout')}</Th>
                <Th>{t('dashboard.thStatus')}</Th>
              </Tr>
            </THead>
            <TBody>
              {recent.length === 0 ? (
                <EmptyRow message={t('dashboard.noLoans')} />
              ) : (
                recent.map(l => (
                  <Tr key={l.id}>
                    <Td>{l.bookTitle ?? '—'}</Td>
                    <Td className="hidden mob:table-cell">{l.memberName ?? '—'}</Td>
                    <Td className="mono hidden mob:table-cell">{fmtDate(l.checkoutDate, lang)}</Td>
                    <Td>
                      {l.status === 'RETURNED' ? (
                        <Badge variant="slate">{t('common.status.returned')}</Badge>
                      ) : l.overdue ? (
                        <Badge variant="red">{t('common.status.overdue')}</Badge>
                      ) : (
                        <Badge variant="amber">{t('common.status.pending')}</Badge>
                      )}
                    </Td>
                  </Tr>
                ))
              )}
            </TBody>
          </Table>
        </div>

        <div className="rounded-card border border-line bg-card shadow-card">
          <div className="flex items-center justify-between gap-3 border-b border-line px-[18px] py-3.5">
            <h2 className="text-[14.5px] font-semibold">{t('dashboard.attention')}</h2>
            <span className="text-[12.5px] text-muted">{t('dashboard.attentionSub')}</span>
          </div>
          {overdueList.length === 0 ? (
            <div className="px-4 py-8 text-center text-[13px] text-muted">{t('dashboard.noOpenOverdue')}</div>
          ) : (
            overdueList.map(l => (
              <div
                key={l.id}
                className="flex items-start gap-2.5 border-b border-line px-[18px] py-3 last:border-b-0"
              >
                <span className="mt-px text-danger">
                  <IconAlert size={15} />
                </span>
                <div>
                  <div className="text-[13.5px] font-semibold">{l.bookTitle}</div>
                  <div className="text-xs text-muted">
                    {t('dashboard.returnedTo', { name: l.memberName ?? '—', date: fmtDate(l.dueDate, lang) })}
                  </div>
                </div>
              </div>
            ))
          )}
        </div>
      </div>
    </>
  )
}

function StatCard({
  dot,
  label,
  value,
  delta,
  danger = false
}: {
  dot: string
  label: string
  value: number
  delta: string
  danger?: boolean
}) {
  return (
    <div className="rounded-card border border-line bg-card p-4 px-[18px] shadow-card">
      <div className="flex items-center gap-2 text-[12.5px] font-medium text-muted">
        <span className="inline-block h-2 w-2 rounded-full" style={{ background: dot }} />
        {label}
      </div>
      <div className={`mt-1.5 text-[28px] font-bold tracking-[-0.02em] ${danger ? 'text-danger' : ''}`}>{value}</div>
      <div className="mt-1 text-xs text-muted">{delta}</div>
    </div>
  )
}
