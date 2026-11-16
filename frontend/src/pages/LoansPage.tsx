import { forwardRef, useEffect, useImperativeHandle, useRef, useState } from 'react'
import { ApiError } from '../lib/api'
import { useToast } from '../lib/toast'
import { addDaysISO, fmtDate } from '../lib/format'
import { useLoans, useLoanMutations, LOAN_PAGE_SIZE, type Loan, type LoanReq } from '../hooks/use-loans'
import { useBooks, type Book } from '../hooks/use-books'
import { useActiveMembers, type Member } from '../hooks/use-members'
import { Badge } from '../components/ui/badge'
import { Button } from '../components/ui/button'
import { Dialog, DialogBody, DialogFoot, DialogHead, Field } from '../components/ui/dialog'
import { EmptyRow, Table, TBody, Td, Th, THead, Tr } from '../components/ui/table'
import { SortableTh, type SortState } from '../components/ui/sortable-th'
import { Pagination } from '../components/ui/pagination'
import { Select } from '../components/ui/select'
import { Combobox } from '../components/ui/combobox'
import { Input } from '../components/ui/input'
import { IconCheck, IconPlus, IconSearch } from '../components/icons'

type StatusFilter = 'ALL' | 'PENDING' | 'RETURNED'
type OverdueFilter = 'ALL' | 'yes'

/**
 * Pagina Prestiti: tabella paginata, ricerca per libro/iscritto (parametro
 * `q`), filtri status/overdue, check-out (libro + iscritto) e return.
 * Le righe scadute sono evidenziate.
 */
export function LoansPage() {
  const { toast } = useToast()
  const mutations = useLoanMutations()
  const formRef = useRef<LoanFormHandle>(null)

  const [queryInput, setQueryInput] = useState('')
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState<StatusFilter>('ALL')
  const [overdue, setOverdue] = useState<OverdueFilter>('ALL')
  const [sort, setSort] = useState<SortState | null>(null)
  const [page, setPage] = useState(0)
  const [showNew, setShowNew] = useState(false)

  // Debounce della ricerca (300 ms), azzera la pagina
  useEffect(() => {
    const t = setTimeout(() => {
      setQuery(queryInput.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(t)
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
    size: LOAN_PAGE_SIZE
  })

  const totalPages = Math.max(1, data?.totalPages ?? 1)
  const current = Math.min(page, totalPages - 1)
  const rows = data?.content ?? []
  const from = rows.length ? current * LOAN_PAGE_SIZE + 1 : 0
  const to = current * LOAN_PAGE_SIZE + rows.length

  const erroredRef = useRef(false)
  if (isError && !erroredRef.current) {
    erroredRef.current = true
    toast('Errore', (error as ApiError | undefined)?.message ?? 'Impossibile caricare i prestiti.', 'error')
  }
  if (!isError) erroredRef.current = false

  // Se la pagina corrente è fuori range (es. dopo un cambio di filtri), torna all'ultima
  useEffect(() => {
    if (page > totalPages - 1) setPage(totalPages - 1)
  }, [page, totalPages])

  const books = useBooks({ page: 0, size: 1000 })
  const members = useActiveMembers()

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
              placeholder="Cerca per libro o iscritto…"
              className="pl-[34px]"
              aria-label="Cerca prestito"
            />
          </div>
          <Select
            value={status}
            onChange={e => {
              setStatus(e.target.value as StatusFilter)
              setPage(0)
            }}
            className="w-[170px]"
            aria-label="Filtra per stato"
          >
            <option value="ALL">Tutti gli stati</option>
            <option value="PENDING">In corso</option>
            <option value="RETURNED">Restituiti</option>
          </Select>
          <Select
            value={overdue}
            onChange={e => {
              setOverdue(e.target.value as OverdueFilter)
              setPage(0)
            }}
            className="w-[170px]"
            aria-label="Filtra per scadenza"
          >
            <option value="ALL">Tutte le scadenze</option>
            <option value="yes">Solo scaduti</option>
          </Select>
        </div>
        <Button onClick={() => setShowNew(true)}>
          <IconPlus size={14} /> Nuovo prestito
        </Button>
      </div>

      <div className="overflow-x-auto">
        <Table>
          <THead>
            <Tr>
              <SortableTh label="ID" field="id" sort={sort} onSort={cycleSort} className="w-14 hidden mob:table-cell" />
              <Th>Libro</Th>
              <Th className="hidden mob:table-cell">Iscritto</Th>
              <SortableTh label="Consegnato" field="checkoutDate" sort={sort} onSort={cycleSort} className="hidden mob:table-cell" />
              <SortableTh label="Scadenza" field="dueDate" sort={sort} onSort={cycleSort} />
              <SortableTh label="Restituito" field="returnDate" sort={sort} onSort={cycleSort} className="hidden mob:table-cell" />
              <SortableTh label="Stato" field="status" sort={sort} onSort={cycleSort} />
              <Th className="w-[110px]" />
            </Tr>
          </THead>
          <TBody>
            {isPending ? (
              <EmptyRow message="Caricamento…" />
            ) : rows.length === 0 ? (
              <EmptyRow message="Nessun prestito corrisponde ai filtri" />
            ) : (
              rows.map(loan => (
                <Tr key={loan.id}>
                  <Td className="mono w-14 hidden mob:table-cell">#{loan.id}</Td>
                  <Td className="font-semibold">{loan.bookTitle ?? '—'}</Td>
                  <Td className="hidden mob:table-cell">{loan.memberName ?? '—'}</Td>
                  <Td className="mono hidden mob:table-cell">{fmtDate(loan.checkoutDate)}</Td>
                  <Td className={loan.overdue ? 'mono font-bold text-danger' : 'mono'}>
                    {fmtDate(loan.dueDate)}
                  </Td>
                  <Td className="mono hidden mob:table-cell">{fmtDate(loan.returnDate)}</Td>
                  <Td>{<LoanStatusBadge loan={loan} />}</Td>
                  <Td className="text-right">
                    <div className="flex justify-end gap-1.5">
                      {loan.status === 'PENDING' ? (
                        <Button
                          variant="outline"
                          size="sm"
                          disabled={mutations.retake.isPending}
                          onClick={() =>
                            mutations.retake.mutate(loan.id ?? 0, {
                              onSuccess: res =>
                                toast('Prestito restituito', `«${res.bookTitle ?? loan.bookTitle ?? '—'}» torna disponibile.`),
                              onError: e => {
                                const err = e as ApiError
                                toast(err.status === 400 ? 'Impossibile restituire' : 'Errore', err.message, 'error')
                              }
                            })
                          }
                        >
                          <IconCheck size={13} /> <span className="hidden mob:inline">Rendi</span>
                        </Button>
                      ) : (
                        <span className="text-xs text-muted">—</span>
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
      />

      {/* Dialog nuovo prestito */}
      <Dialog open={showNew} onClose={() => setShowNew(false)}>
        <DialogHead title="Nuovo prestito" onClose={() => setShowNew(false)} />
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
                  'Prestito creato',
                  `«${res.bookTitle}» consegnato a ${res.memberName} · scadenza ${fmtDate(res.dueDate)}.`
                )
                setShowNew(false)
              },
              onError: e => {
                const err = e as ApiError
                toast(err.status === 400 ? '400 — Prestito non valido' : 'Errore', err.message, 'error')
              }
            })
          }
        />
        <DialogFoot>
          <Button variant="outline" onClick={() => setShowNew(false)}>
            Annulla
          </Button>
          <Button disabled={mutations.create.isPending || books.isPending || members.isPending} onClick={() => formRef.current?.submit()}>
            Consegna
          </Button>
        </DialogFoot>
      </Dialog>
    </div>
  )
}

function LoanStatusBadge({ loan }: { loan: Loan }) {
  if (loan.status === 'RETURNED') return <Badge variant="slate">Restituito</Badge>
  return loan.overdue ? <Badge variant="red">Scaduto</Badge> : <Badge variant="amber">In corso</Badge>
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
  const { toast } = useToast()
  const [book, setBook] = useState<Book | null>(null)
  const [member, setMember] = useState<Member | null>(null)
  const [dueDate, setDueDate] = useState(addDaysISO(14))

  useImperativeHandle(ref, () => ({
    submit() {
      if (!book || !member) {
        toast('Dati mancanti', 'Seleziona libro e iscritto.', 'error')
        return
      }
      onSubmit({ bookId: book.id ?? 0, memberId: member.id ?? 0, dueDate: dueDate || addDaysISO(14) })
    }
  }))

  const emptyHint = (list: unknown[], label: string) =>
    list.length === 0 && !loading ? `Nessun ${label} al momento.` : undefined

  return (
    <DialogBody>
      <Field
        label="Libro"
        required
        hint={emptyHint(books, 'libro disponibile') ?? 'Vengono elencati solo i libri con almeno una copia disponibile.'}
      >
        <Combobox
          items={books}
          selected={book}
          onSelect={setBook}
          onClear={() => setBook(null)}
          getOptionLabel={b => `${b.title} — ${b.author ?? '—'}`}
          filterText={(b, q) => `${b.title} ${b.author ?? ''}`.toLowerCase().includes(q)}
          placeholder="Cerca per titolo o autore…"
          loading={loading && books.length === 0}
          emptyText="Nessun libro trovato."
          aria-label="Cerca libro"
        />
      </Field>
      <Field
        label="Iscritto"
        required
        hint={emptyHint(members, 'iscritto attivo') ?? 'Vengono elencati solo gli iscritti <b>attivi</b>.'}
      >
        <Combobox
          items={members}
          selected={member}
          onSelect={setMember}
          onClear={() => setMember(null)}
          getOptionLabel={m => `${m.firstName} ${m.lastName}`}
          filterText={(m, q) => `${m.firstName} ${m.lastName}`.toLowerCase().includes(q)}
          placeholder="Cerca per nome o cognome…"
          loading={loading && members.length === 0}
          emptyText="Nessun iscritto trovato."
          aria-label="Cerca iscritto"
        />
      </Field>
      <Field label="Data di scadenza" hint="Default: 14 giorni dalla consegna.">
        <Input type="date" value={dueDate} onChange={e => setDueDate(e.target.value)} />
      </Field>
    </DialogBody>
  )
})
