import {
  forwardRef,
  useEffect,
  useImperativeHandle,
  useRef,
  useState
} from 'react'
import { ApiError } from '../lib/api'
import { useToast } from '../lib/toast'
import { fmtDate } from '../lib/format'
import { useBooks, useBookMutations, BOOK_PAGE_SIZE, type Book, type BookReq } from '../hooks/use-books'
import { Badge } from '../components/ui/badge'
import { Button } from '../components/ui/button'
import { Dialog, DialogBody, DialogFoot, DialogHead, Field, FieldRow } from '../components/ui/dialog'
import { EmptyRow, Table, TBody, Td, Th, THead, Tr } from '../components/ui/table'
import { SortableTh, type SortState } from '../components/ui/sortable-th'
import { Pagination } from '../components/ui/pagination'
import { Input } from '../components/ui/input'
import { Select } from '../components/ui/select'
import { IconPencil, IconPlus, IconSearch, IconTrash } from '../components/icons'

type StatusFilter = 'ALL' | 'AVAILABLE' | 'CHECKED_OUT'

export interface BookFormHandle {
  submit: () => void
}

/**
 * Pagina Libri: tabella paginata, filtri titolo/stato, form create/edit in
 * dialog, delete con conferma (400 se prestiti in corso, 404 se inesistente).
 */
export function BooksPage() {
  const { toast } = useToast()
  const mutations = useBookMutations()
  const formRef = useRef<BookFormHandle>(null)

  const [titleInput, setTitleInput] = useState('')
  const [title, setTitle] = useState('')
  // FE8: filtro lingua (debounced come la ricerca titolo)
  const [languageInput, setLanguageInput] = useState('')
  const [language, setLanguage] = useState('')
  const [status, setStatus] = useState<StatusFilter>('ALL')
  const [sort, setSort] = useState<SortState | null>(null)
  const [page, setPage] = useState(0)

  const [editor, setEditor] = useState<{ mode: 'create' } | { mode: 'edit'; book: Book } | null>(null)
  const [deleting, setDeleting] = useState<Book | null>(null)

  // Debounce della ricerca (300 ms), azzera la pagina
  useEffect(() => {
    const t = setTimeout(() => {
      setTitle(titleInput.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(t)
  }, [titleInput])

  // FE8: debounce del filtro lingua (300 ms), azzera la pagina
  useEffect(() => {
    const t = setTimeout(() => {
      setLanguage(languageInput.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(t)
  }, [languageInput])

  // FE6: ciclo asc → desc → nessuno; al cambio di ordine azzera la pagina
  const cycleSort = (field: string) => {
    setPage(0)
    setSort(prev => {
      if (!prev || prev.field !== field) return { field, dir: 'asc' }
      if (prev.dir === 'asc') return { field, dir: 'desc' }
      return null
    })
  }

  const { data, isPending, isError, error } = useBooks({
    title: title || undefined,
    language: language || undefined,
    status: status === 'ALL' ? undefined : status,
    sort: sort ? `${sort.field},${sort.dir}` : undefined,
    page,
    size: BOOK_PAGE_SIZE
  })

  const totalPages = Math.max(1, data?.totalPages ?? 1)
  const current = Math.min(page, totalPages - 1)
  const rows = data?.content ?? []
  const from = rows.length ? current * BOOK_PAGE_SIZE + 1 : 0
  const to = current * BOOK_PAGE_SIZE + rows.length

  // Toast una sola volta per errore di caricamento
  const erroredRef = useRef(false)
  useEffect(() => {
    if (isError) {
      if (!erroredRef.current) {
        toast('Errore', (error as ApiError | undefined)?.message ?? 'Impossibile caricare i libri.', 'error')
        erroredRef.current = true
      }
    } else {
      erroredRef.current = false
    }
  }, [isError, error, toast])

  // Se la pagina corrente è fuori range (es. dopo un delete), torna all'ultima
  useEffect(() => {
    if (page > totalPages - 1) setPage(totalPages - 1)
  }, [page, totalPages])

  const saving = mutations.create.isPending || mutations.update.isPending

  return (
    <div className="rounded-card border border-line bg-card shadow-card">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-line px-[18px] py-3.5">
        <div className="flex flex-1 flex-wrap items-center gap-2.5">
          <div className="relative flex-1 max-w-[320px] min-w-[200px]">
            <span className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-faint">
              <IconSearch size={15} />
            </span>
            <Input
              value={titleInput}
              onChange={e => setTitleInput(e.target.value)}
              placeholder="Cerca per titolo…"
              className="pl-[34px]"
              aria-label="Cerca per titolo"
            />
          </div>
          <Input
            value={languageInput}
            onChange={e => setLanguageInput(e.target.value)}
            placeholder="Lingua…"
            className="w-[130px]"
            aria-label="Filtra per lingua"
          />
          <Select
            value={status}
            onChange={e => {
              setStatus(e.target.value as StatusFilter)
              setPage(0)
            }}
            className="w-[160px]"
            aria-label="Filtra per stato"
          >
            <option value="ALL">Tutti gli stati</option>
            <option value="AVAILABLE">Disponibile</option>
            <option value="CHECKED_OUT">In prestito</option>
          </Select>
        </div>
        <Button onClick={() => setEditor({ mode: 'create' })}>
          <IconPlus size={14} /> Nuovo libro
        </Button>
      </div>

      <div className="overflow-x-auto">
        <Table>
          <THead>
            <Tr>
              <Th className="w-14 hidden mob:table-cell">ID</Th>
              <SortableTh label="Titolo" field="title" sort={sort} onSort={cycleSort} />
              <SortableTh label="Autore" field="author" sort={sort} onSort={cycleSort} />
              <Th className="hidden mob:table-cell">ISBN</Th>
              <Th className="hidden mob:table-cell">Genere</Th>
              <Th className="hidden mob:table-cell">Lingua</Th>
              <SortableTh label="Pubbl." field="publishedDate" sort={sort} onSort={cycleSort} className="hidden mob:table-cell" />
              <Th className="hidden mob:table-cell">Copie</Th>
              <SortableTh label="Stato" field="status" sort={sort} onSort={cycleSort} />
              <Th className="w-[110px]" />
            </Tr>
          </THead>
          <TBody>
            {isPending ? (
              <EmptyRow message="Caricamento…" />
            ) : rows.length === 0 ? (
              <EmptyRow message="Nessun libro corrisponde ai filtri" />
            ) : (
              rows.map(book => (
                <Tr key={book.id}>
                  <Td className="mono w-14 hidden mob:table-cell">#{book.id}</Td>
                  <Td className="font-semibold">{book.title ?? '—'}</Td>
                  <Td>{book.author ?? '—'}</Td>
                  <Td className="mono hidden mob:table-cell">{book.isbn ?? '—'}</Td>
                  <Td className="hidden mob:table-cell">{book.genre ?? '—'}</Td>
                  <Td className="hidden mob:table-cell">{book.language ?? '—'}</Td>
                  <Td className="mono hidden mob:table-cell">{fmtDate(book.publishedDate)}</Td>
                  <Td className="mono hidden mob:table-cell">{book.availableCopies}/{book.copies}</Td>
                  <Td>
                    <BookStatusBadge book={book} />
                  </Td>
                  <Td className="text-right">
                    <div className="flex justify-end gap-1.5">
                      <Button
                        variant="outline"
                        size="sm"
                        title="Modifica"
                        onClick={() => setEditor({ mode: 'edit', book })}
                      >
                        <IconPencil size={13} /> <span className="hidden mob:inline">Modifica</span>
                      </Button>
                      <Button variant="ghost" size="sm" title="Elimina" onClick={() => setDeleting(book)}>
                        <IconTrash size={13} />
                      </Button>
                    </div>
                  </Td>
                </Tr>
              ))
            )}
          </TBody>
        </Table>
      </div>

      <Pagination page={current + 1} pages={totalPages} from={from} to={to} total={data?.totalElements ?? 0} onPage={setPage} />

      {/* Dialog create/edit */}
      <Dialog open={editor !== null} onClose={() => setEditor(null)}>
        <DialogHead title={editor?.mode === 'edit' ? 'Modifica libro' : 'Nuovo libro'} onClose={() => setEditor(null)} />
        {editor ? (
          <BookForm
            key={editor.mode === 'edit' ? editor.book.id : 'new'}
            ref={formRef}
            initial={editor.mode === 'edit' ? editor.book : undefined}
            onSubmit={payload => {
              const isEdit = editor.mode === 'edit'
              const opts = {
                onSuccess: () => {
                  toast(
                    isEdit ? 'Libro aggiornato' : 'Libro aggiunto',
                    isEdit ? `«${payload.title}» modificato.` : `«${payload.title}» è disponibile per il prestito.`
                  )
                  setEditor(null)
                },
                onError: (e: unknown) => toast('Errore', errMsg(e), 'error')
              }
              if (isEdit && editor.book.id !== undefined) {
                mutations.update.mutate({ id: editor.book.id, book: payload }, opts)
              } else {
                mutations.create.mutate(payload, opts)
              }
            }}
          />
        ) : null}
        <DialogFoot>
          <Button variant="outline" onClick={() => setEditor(null)}>
            Annulla
          </Button>
          <Button disabled={saving} onClick={() => formRef.current?.submit()}>
            {editor?.mode === 'edit' ? 'Salva' : 'Aggiungi'}
          </Button>
        </DialogFoot>
      </Dialog>

      {/* Conferma delete (danger) */}
      <Dialog open={deleting !== null} onClose={() => setDeleting(null)} danger>
        <DialogHead title="Eliminare il libro?" danger onClose={() => setDeleting(null)} />
        <DialogBody>
          <p className="text-[13.5px]">
            Stai per eliminare <b>«{deleting?.title}»</b> {deleting?.author ? `di ${deleting.author}` : ''}. Questa
            azione non può essere annullata.
          </p>
        </DialogBody>
        <DialogFoot>
          <Button variant="outline" onClick={() => setDeleting(null)}>
            Annulla
          </Button>
          <Button
            variant="danger"
            disabled={mutations.remove.isPending}
            onClick={() => {
              const book = deleting
              if (!book?.id) return
              mutations.remove.mutate(book.id, {
                onSuccess: () => {
                  setDeleting(null)
                  toast('Libro eliminato', `«${book.title}» rimosso dal catalogo.`)
                },
                onError: e => {
                  const err = e as ApiError
                  if (err.status === 400) {
                    toast('Impossibile eliminare', err.message, 'error')
                  } else if (err.status === 404) {
                    setDeleting(null)
                    toast('Libro non trovato', 'Il libro non esiste più.', 'error')
                  } else {
                    toast('Errore', errMsg(e), 'error')
                  }
                }
              })
            }}
          >
            {mutations.remove.isPending ? 'Eliminazione…' : 'Elimina'}
          </Button>
        </DialogFoot>
      </Dialog>
    </div>
  )
}

function BookStatusBadge({ book }: { book: Book }) {
  return book.status === 'CHECKED_OUT' ? (
    <Badge variant="amber">In prestito</Badge>
  ) : (
    <Badge variant="green">Disponibile</Badge>
  )
}

/** Form libro: create/edit (lo stato non è modificabile: gestito dai prestiti). */
const BookForm = forwardRef<BookFormHandle, { initial?: Book; onSubmit: (payload: BookReq) => void }>(
  function BookForm({ initial, onSubmit }, ref) {
    const { toast } = useToast()
    const [title, setTitle] = useState(initial?.title ?? '')
    const [author, setAuthor] = useState(initial?.author ?? '')
    const [isbn, setIsbn] = useState(initial?.isbn ?? '')
    const [genre, setGenre] = useState(initial?.genre ?? '')
    const [publishedDate, setPublishedDate] = useState(initial?.publishedDate ?? '')
    // FE7: copie (≥ 1); vuoto → default API (1 al create, invariata all'edit)
    const [copies, setCopies] = useState(initial?.copies ? String(initial.copies) : '')
    // FE8: lingua (es. "Italiano", "English"); vuoto → nessuna lingua
    const [language, setLanguage] = useState(initial?.language ?? '')

    useImperativeHandle(ref, () => ({
      submit() {
        const t = title.trim()
        const a = author.trim()
        if (!t || !a) {
          toast('Dati mancanti', 'Titolo e autore sono obbligatori (validazione 400).', 'error')
          return
        }
        const c = copies.trim() ? Number.parseInt(copies, 10) : undefined
        if (c !== undefined && (!Number.isInteger(c) || c < 1)) {
          toast('Copie non valide', 'Il numero di copie deve essere un intero ≥ 1 (validazione 400).', 'error')
          return
        }
        onSubmit({
          title: t,
          author: a,
          isbn: isbn.trim() || undefined,
          genre: genre.trim() || undefined,
          language: language.trim() || undefined,
          publishedDate: publishedDate || undefined,
          copies: c,
          // l'API imposta lo stato dal request: al create nasce AVAILABLE,
          // all'edit si preserva lo stato attuale (gestito dai prestiti)
          status: initial ? (initial.status ?? 'AVAILABLE') : 'AVAILABLE'
        })
      }
    }))

    return (
      <DialogBody>
        <Field label="Titolo" required>
          <Input value={title} onChange={e => setTitle(e.target.value)} placeholder="Es. Il nome della rosa" />
        </Field>
        <Field label="Autore" required>
          <Input value={author} onChange={e => setAuthor(e.target.value)} placeholder="Es. Umberto Eco" />
        </Field>
        <FieldRow>
          <Field label="ISBN">
            <Input value={isbn} onChange={e => setIsbn(e.target.value)} placeholder="978-…" />
          </Field>
          <Field label="Genere">
            <Input value={genre} onChange={e => setGenre(e.target.value)} placeholder="Romanzo, Poesia…" />
          </Field>
        </FieldRow>
        <FieldRow>
          <Field label="Data di pubblicazione">
            <Input type="date" value={publishedDate} onChange={e => setPublishedDate(e.target.value)} />
          </Field>
          <Field label="Copie" hint="≥ 1 (default 1)">
            <Input type="number" min={1} step={1} value={copies} onChange={e => setCopies(e.target.value)} placeholder="1" />
          </Field>
        </FieldRow>
        <Field label="Lingua" hint="Es. Italiano, English">
          <Input value={language} onChange={e => setLanguage(e.target.value)} placeholder="Italiano, English…" />
        </Field>
        {initial ? (
          <p className="text-[11.5px] text-muted">
            Lo stato (disponibile / in prestito) è gestito dai prestiti, non modificabile qui.
          </p>
        ) : null}
      </DialogBody>
    )
  }
)

function errMsg(e: unknown): string {
  return e instanceof Error ? e.message : 'Errore imprevisto'
}
