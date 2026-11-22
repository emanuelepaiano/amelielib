import { forwardRef, useEffect, useImperativeHandle, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { ApiError } from '../lib/api'
import { useToast } from '../lib/toast'
import { fmtDate } from '../lib/format'
import { useI18n, type MessageKey } from '../i18n'
import { useLoans, useLoanMutations, type Loan, type LoanReq } from '../hooks/use-loans'
import { usePageSize } from '../hooks/use-page-size'
import { useBooks, useBookDetail, type Book } from '../hooks/use-books'
import { useActiveMembers, useMemberDetail, type Member } from '../hooks/use-members'
import { Badge } from '../components/ui/badge'
import { Button } from '../components/ui/button'
import { Dialog, DialogBody, DialogFoot, DialogHead, Field } from '../components/ui/dialog'
import { EmptyRow, Table, TBody, Td, Th, THead, Tr } from '../components/ui/table'
import { SortableTh, type SortState } from '../components/ui/sortable-th'
import { Pagination } from '../components/ui/pagination'
import { Select } from '../components/ui/select'
import { Combobox } from '../components/ui/combobox'
import { Input } from '../components/ui/input'
import { Popover } from '../components/ui/popover'
import { IconCheck, IconMapPin, IconPlus, IconSearch } from '../components/icons'
import { CsvToolbar } from '../components/csv-toolbar'

type StatusFilter = 'ALL' | 'PENDING' | 'RETURNED'
type OverdueFilter = 'ALL' | 'yes'

/**
 * Pagina Prestiti: tabella paginata, ricerca per libro/iscritto (parametro
 * `q`), filtri status/overdue, check-out (libro + iscritto) e return.
 * Le righe scadute sono evidenziate.
 * FE10: tutte le stringhe per l'utente vengono dai dizionari i18n (it/en).
 * AM8: pulsante "Localizza" sulla riga — popover con la posizione del libro
 * (`locationName`) o "Posizione non registrata".
 * UX3: titolo del libro e nome dell'iscritto cliccabili — popup con le
 * informazioni del libro e dell'iscritto (contatti + indirizzo).
 */
export function LoansPage() {
  const { t, lang } = useI18n()
  const { toast } = useToast()
  const mutations = useLoanMutations()
  const formRef = useRef<LoanFormHandle>(null)

  // AM9 (TAM9.2): i filtri `status`/`overdue` vivono nei URL search params
  // (fonte di verità unica): la dashboard ci naviga con ?status=…&overdue=…
  // e il cambio dei selettori aggiorna l'URL (condivisibile e persistente).
  const [searchParams, setSearchParams] = useSearchParams()
  const statusParam = searchParams.get('status')
  const status: StatusFilter =
    statusParam === 'PENDING' || statusParam === 'RETURNED' ? statusParam : 'ALL'
  const overdueParam = searchParams.get('overdue')
  const overdue: OverdueFilter = overdueParam === 'true' ? 'yes' : 'ALL'
  const setStatus = (value: StatusFilter) => {
    const next = new URLSearchParams(searchParams)
    if (value === 'ALL') next.delete('status')
    else next.set('status', value)
    setSearchParams(next)
    setPage(0)
  }
  const setOverdue = (value: OverdueFilter) => {
    const next = new URLSearchParams(searchParams)
    if (value === 'ALL') next.delete('overdue')
    else next.set('overdue', 'true')
    setSearchParams(next)
    setPage(0)
  }

  const [queryInput, setQueryInput] = useState('')
  const [query, setQuery] = useState('')
  const [sort, setSort] = useState<SortState | null>(null)
  const [page, setPage] = useState(0)
  // Dimensione di pagina condivisa (selettore nella barra di paginazione,
  // persistita in localStorage)
  const { size: pageSize, changeSize } = usePageSize()
  const [showNew, setShowNew] = useState(false)
  // LE1: estensione di un prestito attivo (nuova data di scadenza)
  const [extendTarget, setExtendTarget] = useState<Loan | null>(null)
  const [extendDate, setExtendDate] = useState('')
  // AM8: posizione del libro nella riga (pulsante "Localizza" + popover)
  const [localizeLoan, setLocalizeLoan] = useState<Loan | null>(null)
  // UX3: dettagli a popup — prestito di riferimento per il libro/iscritto cliccato
  const [bookDetailTarget, setBookDetailTarget] = useState<Loan | null>(null)
  const [memberDetailTarget, setMemberDetailTarget] = useState<Loan | null>(null)

  // Debounce della ricerca (300 ms), azzera la pagina
  useEffect(() => {
    const timer = setTimeout(() => {
      setQuery(queryInput.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(timer)
  }, [queryInput])

  // FE6: ciclo asc → desc → nessuno; al cambio di ordine azzera la pagina
  const cycleSort = (field: string) => {
    setPage(0)
    setSort(prev => {
      if (!prev || prev.field !== field) return { field, dir: 'asc' }
      if (prev.dir === 'asc') return { field, dir: 'desc' }
      return null
    })
  }

  const { data, isPending, isError, error } = useLoans({
    status: status === 'ALL' ? undefined : status,
    overdue: overdue === 'yes',
    query: query || undefined,
    sort: sort ? `${sort.field},${sort.dir}` : undefined,
    page,
    size: pageSize
  })

  const totalPages = Math.max(1, data?.totalPages ?? 1)
  const current = Math.min(page, totalPages - 1)
  const rows = data?.content ?? []
  const from = rows.length ? current * pageSize + 1 : 0
  const to = current * pageSize + rows.length

  const erroredRef = useRef(false)
  if (isError && !erroredRef.current) {
    erroredRef.current = true
    toast(t('common.error'), (error as ApiError | undefined)?.message ?? t('loans.loadError'), 'error')
  }
  if (!isError) erroredRef.current = false

  // Se la pagina corrente è fuori range (es. dopo un cambio di filtri), torna all'ultima
  useEffect(() => {
    if (page > totalPages - 1) setPage(totalPages - 1)
  }, [page, totalPages])

  const books = useBooks({ page: 0, size: 1000 })
  const members = useActiveMembers()
  // UX3: dettaglio libro/iscritto a lazy fetch quando il popup è aperto
  const bookDetail = useBookDetail(bookDetailTarget?.bookId ?? null)
  const memberDetail = useMemberDetail(memberDetailTarget?.memberId ?? null)

  return (
    <div className="rounded-card border border-line bg-card shadow-card">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-line px-[18px] py-3.5">
        <div className="flex flex-1 flex-wrap items-center gap-2.5">
          <div className="relative flex-1 max-w-[320px] min-w-[200px]">
            <span className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-faint">
              <IconSearch size={15} />
            </span>
            <Input
              value={queryInput}
              onChange={e => setQueryInput(e.target.value)}
              placeholder={t('loans.searchPlaceholder')}
              className="pl-[34px]"
              aria-label={t('loans.searchAria')}
            />
          </div>
          <Select
            value={status}
            onChange={e => setStatus(e.target.value as StatusFilter)}
            className="w-[170px]"
            aria-label={t('loans.statusFilterAria')}
          >
            <option value="ALL">{t('loans.statusAll')}</option>
            <option value="PENDING">{t('loans.statusPending')}</option>
            <option value="RETURNED">{t('loans.statusReturned')}</option>
          </Select>
          <Select
            value={overdue}
            onChange={e => setOverdue(e.target.value as OverdueFilter)}
            className="w-[170px]"
            aria-label={t('loans.overdueFilterAria')}
          >
            <option value="ALL">{t('loans.overdueAll')}</option>
            <option value="yes">{t('loans.overdueOnly')}</option>
          </Select>
        </div>
        {/* AM10: export CSV (solo export: l'import dei prestiti non è previsto) */}
        <CsvToolbar table="loans" />
        <Button onClick={() => setShowNew(true)}>
          <IconPlus size={14} /> {t('loans.newLoan')}
        </Button>
      </div>

      <div className="overflow-x-auto">
        <Table>
          <THead>
            <Tr>
              <SortableTh label={t('common.id')} field="id" sort={sort} onSort={cycleSort} className="w-14 hidden mob:table-cell" />
              <Th>{t('loans.thBook')}</Th>
              <Th className="hidden mob:table-cell">{t('loans.thMember')}</Th>
              <SortableTh label={t('loans.thCheckout')} field="checkoutDate" sort={sort} onSort={cycleSort} className="hidden mob:table-cell" />
              <SortableTh label={t('loans.thDue')} field="dueDate" sort={sort} onSort={cycleSort} />
              <SortableTh label={t('loans.thReturn')} field="returnDate" sort={sort} onSort={cycleSort} className="hidden mob:table-cell" />
              <SortableTh label={t('loans.thStatus')} field="status" sort={sort} onSort={cycleSort} />
              <Th className="w-[176px]" />
            </Tr>
          </THead>
          <TBody>
            {isPending ? (
              <EmptyRow message={t('common.loading')} />
            ) : rows.length === 0 ? (
              <EmptyRow message={t('loans.empty')} />
            ) : (
              rows.map(loan => (
                <Tr key={loan.id}>
                  <Td className="mono w-14 hidden mob:table-cell">#{loan.id}</Td>
                  <Td className="font-semibold">
                    {loan.bookTitle ? (
                      /* UX3: click sul titolo → popup con le informazioni del libro */
                      <button
                        type="button"
                        className="cursor-pointer underline-offset-2 decoration-1 decoration-dotted hover:decoration-solid"
                        aria-label={t('loans.detailBookAria', { title: loan.bookTitle })}
                        onClick={() => setBookDetailTarget(loan)}
                      >
                        {loan.bookTitle}
                      </button>
                    ) : (
                      '—'
                    )}
                  </Td>
                  <Td className="hidden mob:table-cell">
                    {loan.memberName ? (
                      /* UX3: click sul nome → popup con contatti e indirizzo dell'iscritto */
                      <button
                        type="button"
                        className="cursor-pointer underline-offset-2 decoration-1 decoration-dotted hover:decoration-solid"
                        aria-label={t('loans.detailMemberAria', { name: loan.memberName })}
                        onClick={() => setMemberDetailTarget(loan)}
                      >
                        {loan.memberName}
                      </button>
                    ) : (
                      '—'
                    )}
                  </Td>
                  <Td className="mono hidden mob:table-cell">{fmtDate(loan.checkoutDate, lang)}</Td>
                  <Td className={loan.overdue ? 'mono font-bold text-danger' : 'mono'}>
                    {fmtDate(loan.dueDate, lang)}
                  </Td>
                  <Td className="mono hidden mob:table-cell">{fmtDate(loan.returnDate, lang)}</Td>
                  <Td>{<LoanStatusBadge loan={loan} />}</Td>
                  <Td className="text-right">
                    <div className="flex justify-end gap-1.5">
                      {/* AM8: posizione del libro (popover; "—" se non registrata) */}
                      <Popover
                        open={localizeLoan?.id === loan.id}
                        onClose={() => setLocalizeLoan(null)}
                        label={t('loans.localizeTitle')}
                        trigger={
                          <Button
                            variant="outline"
                            size="sm"
                            onClick={() => setLocalizeLoan(localizeLoan?.id === loan.id ? null : loan)}
                            aria-label={t('loans.localizeAria')}
                            title={t('loans.localizeAria')}
                          >
                            <IconMapPin size={13} /> <span className="hidden mob:inline">{t('loans.localizeAction')}</span>
                          </Button>
                        }
                        content={loan.locationName ? (
                          <span className="font-medium">{loan.locationName}</span>
                        ) : (
                          <span className="text-muted">{t('loans.localizeEmpty')}</span>
                        )}
                      />
                      {loan.status === 'PENDING' && (
                        <>
                          {/* LE1: estensione (solo prestiti attivi, non scaduti) */}
                          <Button
                            variant="outline"
                            size="sm"
                            onClick={() => {
                              setExtendTarget(loan)
                              setExtendDate(loan.dueDate ?? '')
                            }}
                            title={t('loans.extendDialog')}
                          >
                            <IconPlus size={13} /> <span className="hidden mob:inline">{t('loans.extendAction')}</span>
                          </Button>
                          <Button
                            variant="outline"
                            size="sm"
                            disabled={mutations.retake.isPending}
                            onClick={() =>
                              mutations.retake.mutate(loan.id ?? 0, {
                                onSuccess: res =>
                                  toast(t('loans.returnedToast'), t('loans.returnedMsg', { title: res.bookTitle ?? loan.bookTitle ?? '—' })),
                                onError: e => {
                                  const err = e as ApiError
                                  toast(err.status === 400 ? t('loans.returnImpossible') : t('common.error'), err.message, 'error')
                                }
                              })
                            }
                          >
                            <IconCheck size={13} /> <span className="hidden mob:inline">{t('loans.returnAction')}</span>
                          </Button>
                        </>
                      )}
                    </div>
                  </Td>
                </Tr>
              ))
            )}
          </TBody>
        </Table>
      </div>

      <Pagination
        page={current + 1}
        pages={totalPages}
        from={from}
        to={to}
        total={data?.totalElements ?? 0}
        onPage={setPage}
        size={pageSize}
        onSizeChange={n => {
          changeSize(n)
          setPage(0)
        }}
      />

      {/* Dialog nuovo prestito */}
      <Dialog open={showNew} onClose={() => setShowNew(false)}>
        <DialogHead title={t('loans.newLoan')} onClose={() => setShowNew(false)} />
        {/* FE7: il selettore elenca solo i libri con almeno una copia disponibile (stato aggregato: AVAILABLE) */}
        <LoanForm
          key="new"
          ref={formRef}
          books={books.data?.content?.filter(b => (b.availableCopies ?? 0) > 0) ?? []}
          members={members.data?.content ?? []}
          loading={books.isPending || members.isPending}
          onSubmit={payload =>
            mutations.create.mutate(payload, {
              onSuccess: res => {
                toast(
                  t('loans.createdToast'),
                  t('loans.createdMsg', { title: res.bookTitle ?? '—', name: res.memberName ?? '—', date: fmtDate(res.dueDate, lang) })
                )
                setShowNew(false)
              },
              onError: e => {
                const err = e as ApiError
                toast(err.status === 400 ? t('loans.invalid400') : t('common.error'), err.message, 'error')
              }
            })
          }
        />
        <DialogFoot>
          <Button variant="outline" onClick={() => setShowNew(false)}>
            {t('common.cancel')}
          </Button>
          <Button disabled={mutations.create.isPending || books.isPending || members.isPending} onClick={() => formRef.current?.submit()}>
            {t('loans.confirm')}
          </Button>
        </DialogFoot>
      </Dialog>

      {/* Dialog estensione prestito (LE1) */}
      <Dialog open={extendTarget !== null} onClose={() => setExtendTarget(null)}>
        <DialogHead title={t('loans.extendDialog')} onClose={() => setExtendTarget(null)} />
        <DialogBody>
          <Field label={t('loans.fDue')} hint={t('loans.extendHint')}>
            <Input
              type="date"
              value={extendDate}
              onChange={e => setExtendDate(e.target.value)}
              aria-label={t('loans.fDue')}
            />
          </Field>
        </DialogBody>
        <DialogFoot>
          <Button variant="outline" onClick={() => setExtendTarget(null)}>
            {t('common.cancel')}
          </Button>
          <Button
            disabled={mutations.extend.isPending}
            onClick={() => {
              if (!extendTarget) return
              if (!extendDate) {
                toast(t('common.missingData'), t('loans.extendMissingMsg'), 'error')
                return
              }
              mutations.extend.mutate(
                { id: extendTarget.id ?? 0, dueDate: extendDate },
                {
                  onSuccess: res => {
                    toast(
                      t('loans.extendSavedToast'),
                      t('loans.extendSavedMsg', { title: res.bookTitle ?? extendTarget.bookTitle ?? '—', date: fmtDate(res.dueDate, lang) })
                    )
                    setExtendTarget(null)
                  },
                  onError: e => {
                    const err = e as ApiError
                    toast(t('common.error'), err.message, 'error')
                  }
                }
              )
            }}
          >
            {t('loans.extendSave')}
          </Button>
        </DialogFoot>
      </Dialog>

      {/* UX3: popup informazioni libro (click sul titolo nella riga) */}
      <Dialog open={bookDetailTarget !== null} onClose={() => setBookDetailTarget(null)}>
        <DialogHead
          title={bookDetail.data?.title ?? t('loans.detailBookTitle')}
          onClose={() => setBookDetailTarget(null)}
        />
        <DialogBody>
          {bookDetail.isPending ? (
            <p className="text-[13.5px] text-muted">{t('common.loading')}</p>
          ) : bookDetail.isError ? (
            <p className="text-[13.5px] text-danger">
              {(bookDetail.error as ApiError | undefined)?.message ?? t('common.unexpected')}
            </p>
          ) : (
            <>
              <DetailGrid
                items={[
                  { label: t('books.thAuthor'), value: bookDetail.data.author },
                  { label: t('books.thIsbn'), value: bookDetail.data.isbn },
                  { label: t('books.thGenre'), value: bookDetail.data.genre },
                  { label: t('books.thLanguage'), value: bookDetail.data.language },
                  {
                    label: t('books.thPublished'),
                    value: bookDetail.data.publishedDate ? fmtDate(bookDetail.data.publishedDate, lang) : undefined
                  },
                  {
                    label: t('books.thCopies'),
                    value: `${bookDetail.data.availableCopies ?? 0}/${bookDetail.data.copies ?? 1}`
                  },
                  { label: t('books.thStatus'), value: t(bookStatusKey(bookDetail.data.status)) },
                  { label: t('books.thLocation'), value: bookDetail.data.locationName }
                ]}
              />
              {bookDetail.data.description ? (
                <div className="mt-4">
                  <div className="mb-1 text-[11.5px] font-semibold text-muted">{t('books.thDescription')}</div>
                  <p className="whitespace-pre-line break-words text-[13.5px]">{bookDetail.data.description}</p>
                </div>
              ) : null}
            </>
          )}
        </DialogBody>
      </Dialog>

      {/* UX3: popup informazioni iscritto (click sul nome nella riga) */}
      <Dialog open={memberDetailTarget !== null} onClose={() => setMemberDetailTarget(null)}>
        <DialogHead title={t('loans.detailMemberTitle')} onClose={() => setMemberDetailTarget(null)} />
        <DialogBody>
          {memberDetail.isPending ? (
            <p className="text-[13.5px] text-muted">{t('common.loading')}</p>
          ) : memberDetail.isError ? (
            <p className="text-[13.5px] text-danger">
              {(memberDetail.error as ApiError | undefined)?.message ?? t('common.unexpected')}
            </p>
          ) : (
            <>
              <div className="mb-1.5 text-[11.5px] font-semibold text-muted">{t('loans.detailContacts')}</div>
              <DetailGrid
                items={[
                  { label: t('members.fEmail'), value: memberDetail.data.email },
                  { label: t('members.fPhone'), value: memberDetail.data.phone },
                  {
                    label: t('members.fStatus'),
                    value: memberDetail.data.active ? t('common.status.active') : t('common.status.inactive')
                  },
                  {
                    label: t('members.thRegistered'),
                    value: memberDetail.data.registrationDate ? fmtDate(memberDetail.data.registrationDate, lang) : undefined
                  }
                ]}
              />
              <div className="mb-1.5 mt-4 text-[11.5px] font-semibold text-muted">{t('loans.detailAddressTitle')}</div>
              {hasAddress(memberDetail.data) ? (
                <DetailGrid
                  items={[
                    { label: t('members.fStreet'), value: memberDetail.data.street },
                    { label: t('members.fZip'), value: memberDetail.data.zipCode },
                    { label: t('members.fCity'), value: memberDetail.data.city },
                    { label: t('members.fProvince'), value: memberDetail.data.province }
                  ]}
                />
              ) : (
                <p className="text-[13.5px] text-muted">{t('loans.detailNoAddress')}</p>
              )}
            </>
          )}
        </DialogBody>
      </Dialog>
    </div>
  )
}

function LoanStatusBadge({ loan }: { loan: Loan }) {
  const { t } = useI18n()
  if (loan.status === 'RETURNED') return <Badge variant="slate">{t('common.status.returned')}</Badge>
  return loan.overdue ? <Badge variant="red">{t('common.status.overdue')}</Badge> : <Badge variant="amber">{t('common.status.pending')}</Badge>
}

/** UX3: chiave i18n dello stato del libro (popup dettagli). */
function bookStatusKey(status?: Book['status']): MessageKey {
  if (status === 'CHECKED_OUT') return 'common.status.checkedOut'
  if (status === 'RETURNED') return 'common.status.returned'
  return 'common.status.available'
}

/** UX3: l'iscritto ha un indirizzo di domicilio registrato? */
function hasAddress(member: Member): boolean {
  return Boolean(member.street || member.zipCode || member.city || member.province)
}

/** UX3: griglia etichetta/valore per i popup di dettaglio (libro/iscritto). */
function DetailGrid({ items }: { items: { label: string; value?: string | null }[] }) {
  return (
    <dl className="grid grid-cols-2 gap-x-3 gap-y-2.5">
      {items.map(item => (
        <div key={item.label} className="min-w-0">
          <dt className="text-[11.5px] font-semibold text-muted">{item.label}</dt>
          <dd className="break-words text-[13.5px]">{item.value ?? '—'}</dd>
        </div>
      ))}
    </dl>
  )
}

export interface LoanFormHandle {
  submit: () => void
}

/** Form check-out: libro (solo con copie disponibili, FE7), iscritto (solo attivi), scadenza. */
const LoanForm = forwardRef<
  LoanFormHandle,
  {
    books: Book[]
    members: Member[]
    loading: boolean
    onSubmit: (payload: LoanReq) => void
  }
>(function LoanForm({ books, members, loading, onSubmit }, ref) {
  const { t } = useI18n()
  const { toast } = useToast()
  const [book, setBook] = useState<Book | null>(null)
  const [member, setMember] = useState<Member | null>(null)
  // AV1/B-29: senza data esplicita il campo resta vuoto e l'API applica la
  // durata predefinita configurata (impostazioni avanzate), non una costante
  const [dueDate, setDueDate] = useState('')

  useImperativeHandle(ref, () => ({
    submit() {
      if (!book || !member) {
        toast(t('common.missingData'), t('loans.fMissingMsg'), 'error')
        return
      }
      onSubmit({ bookId: book.id ?? 0, memberId: member.id ?? 0, dueDate: dueDate || undefined })
    }
  }))

  const emptyHint = (list: unknown[], key: MessageKey) =>
    list.length === 0 && !loading ? t(key) : undefined

  return (
    <DialogBody>
      <Field
        label={t('loans.fBook')}
        required
        hint={emptyHint(books, 'loans.noAvailableBook') ?? t('loans.fBookHint')}
      >
        <Combobox
          items={books}
          selected={book}
          onSelect={setBook}
          onClear={() => setBook(null)}
          getOptionLabel={b => `${b.title} — ${b.author ?? '—'}`}
          filterText={(b, q) => `${b.title} ${b.author ?? ''}`.toLowerCase().includes(q)}
          placeholder={t('loans.fBookSearchPh')}
          loading={loading && books.length === 0}
          emptyText={t('loans.fBookEmpty')}
          aria-label={t('loans.fBookAria')}
        />
      </Field>
      <Field
        label={t('loans.fMember')}
        required
        hint={
          emptyHint(members, 'loans.noActiveMember') ?? (
            <>
              {t('loans.fMemberHintBefore')}
              <b>{t('loans.fMemberActive')}</b>
              {t('loans.fMemberHintAfter')}
            </>
          )
        }
      >
        <Combobox
          items={members}
          selected={member}
          onSelect={setMember}
          onClear={() => setMember(null)}
          getOptionLabel={m => `${m.firstName} ${m.lastName}`}
          filterText={(m, q) => `${m.firstName} ${m.lastName}`.toLowerCase().includes(q)}
          placeholder={t('loans.fMemberSearchPh')}
          loading={loading && members.length === 0}
          emptyText={t('loans.fMemberEmpty')}
          aria-label={t('loans.fMemberAria')}
        />
      </Field>
      <Field label={t('loans.fDue')} hint={t('loans.fDueHint')}>
        <Input type="date" value={dueDate} onChange={e => setDueDate(e.target.value)} />
      </Field>
    </DialogBody>
  )
})
