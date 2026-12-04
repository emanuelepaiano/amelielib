import {
  forwardRef,
  useEffect,
  useImperativeHandle,
  useRef,
  useState
} from 'react'
import { useSearchParams } from 'react-router-dom'
import { ApiError } from '../lib/api'
import { useToast } from '../lib/toast'
import { fmtDate } from '../lib/format'
import { useI18n } from '../i18n'
import { useBooks, useBookMutations, type Book, type BookReq } from '../hooks/use-books'
import { useAllLocations, type Location } from '../hooks/use-locations'
import { useAllTags, useTagMutations, type Tag } from '../hooks/use-tags'
import { usePageSize } from '../hooks/use-page-size'
import { Badge } from '../components/ui/badge'
import { Button } from '../components/ui/button'
import { Dialog, DialogBody, DialogFoot, DialogHead, Field, FieldRow } from '../components/ui/dialog'
import { EmptyRow, Table, TBody, Td, Th, THead, Tr } from '../components/ui/table'
import { SortableTh, type SortState } from '../components/ui/sortable-th'
import { Pagination } from '../components/ui/pagination'
import { Input } from '../components/ui/input'
import { Select } from '../components/ui/select'
import { Textarea } from '../components/ui/textarea'
import { Combobox } from '../components/ui/combobox'
import { TagChips } from '../components/tag-chips'
import { IconPencil, IconPlus, IconSearch, IconTrash } from '../components/icons'
import { CsvToolbar } from '../components/csv-toolbar'

type StatusFilter = 'ALL' | 'AVAILABLE' | 'CHECKED_OUT'

export interface BookFormHandle {
  submit: () => void
}

/**
 * Pagina Libri: tabella paginata, filtri titolo/stato, form create/edit in
 * dialog, delete con conferma (400 se prestiti in corso, 404 se inesistente).
 * FE10: tutte le stringhe per l'utente vengono dai dizionari i18n (it/en).
 */
export function BooksPage() {
  const { t, lang } = useI18n()
  const { toast } = useToast()
  const mutations = useBookMutations()
  const formRef = useRef<BookFormHandle>(null)
  // AM7: posizioni per il filtro della pagina e il combobox del form
  const allLocations = useAllLocations()
  const locations = allLocations.data?.content ?? []
  // Dimensione di pagina condivisa (selettore nella barra di paginazione,
  // persistita in localStorage)
  const { size: pageSize, changeSize } = usePageSize()

  // AM9 (TAM9.2): il filtro `status` vive nei URL search params (fonte di
  // verità unica): la dashboard ci naviga con ?status=… e il cambio del
  // selettore aggiorna l'URL (condivisibile, persistente, testabile).
  const [searchParams, setSearchParams] = useSearchParams()
  const statusParam = searchParams.get('status')
  const status: StatusFilter =
    statusParam === 'AVAILABLE' || statusParam === 'CHECKED_OUT' ? statusParam : 'ALL'
  const setStatus = (value: StatusFilter) => {
    const next = new URLSearchParams(searchParams)
    if (value === 'ALL') next.delete('status')
    else next.set('status', value)
    setSearchParams(next)
    setPage(0)
  }

  const [titleInput, setTitleInput] = useState('')
  const [title, setTitle] = useState('')
  // FE8: filtro lingua (debounced come la ricerca titolo)
  const [languageInput, setLanguageInput] = useState('')
  const [language, setLanguage] = useState('')
  // AM6: filtro genere (debounced come la ricerca titolo)
  const [genreInput, setGenreInput] = useState('')
  const [genre, setGenre] = useState('')
  // AM7: filtro per posizione (ID esatto)
  const [locationId, setLocationId] = useState<number | null>(null)
  // AM15: filtro per tag (nome esatto, case-insensitive)
  const [tag, setTag] = useState<string | null>(null)
  // AM15: tag per il filtro della pagina e il campo chip del form
  const allTags = useAllTags()
  const tags = allTags.data?.content ?? []
  const [sort, setSort] = useState<SortState | null>(null)
  const [page, setPage] = useState(0)

  const [editor, setEditor] = useState<{ mode: 'create' } | { mode: 'edit'; book: Book } | null>(null)
  const [deleting, setDeleting] = useState<Book | null>(null)

  // Debounce della ricerca (300 ms), azzera la pagina
  useEffect(() => {
    const timer = setTimeout(() => {
      setTitle(titleInput.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(timer)
  }, [titleInput])

  // FE8: debounce del filtro lingua (300 ms), azzera la pagina
  useEffect(() => {
    const timer = setTimeout(() => {
      setLanguage(languageInput.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(timer)
  }, [languageInput])

  // AM6: debounce del filtro genere (300 ms), azzera la pagina
  useEffect(() => {
    const timer = setTimeout(() => {
      setGenre(genreInput.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(timer)
  }, [genreInput])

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
    genre: genre || undefined,
    locationId: locationId ?? undefined,
    tag: tag ?? undefined,
    status: status === 'ALL' ? undefined : status,
    sort: sort ? `${sort.field},${sort.dir}` : undefined,
    page,
    size: pageSize
  })

  const totalPages = Math.max(1, data?.totalPages ?? 1)
  const current = Math.min(page, totalPages - 1)
  const rows = data?.content ?? []
  const from = rows.length ? current * pageSize + 1 : 0
  const to = current * pageSize + rows.length

  // Toast una sola volta per errore di caricamento
  const erroredRef = useRef(false)
  useEffect(() => {
    if (isError) {
      if (!erroredRef.current) {
        toast(t('common.error'), (error as ApiError | undefined)?.message ?? t('books.loadError'), 'error')
        erroredRef.current = true
      }
    } else {
      erroredRef.current = false
    }
  }, [isError, error, toast, t])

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
              placeholder={t('books.searchPlaceholder')}
              className="pl-[34px]"
              aria-label={t('books.searchAria')}
            />
          </div>
          <Input
            value={languageInput}
            onChange={e => setLanguageInput(e.target.value)}
            placeholder={t('books.languagePlaceholder')}
            className="w-[130px]"
            aria-label={t('books.languageAria')}
          />
          <Input
            value={genreInput}
            onChange={e => setGenreInput(e.target.value)}
            placeholder={t('books.genrePlaceholder')}
            className="w-[130px]"
            aria-label={t('books.genreAria')}
          />
          {/* AM7: filtro per posizione (combobox con ricerca, azzera la pagina) */}
          <Combobox
            items={locations}
            selected={locations.find(l => l.id === locationId) ?? null}
            onSelect={loc => {
              setLocationId(loc.id ?? null)
              setPage(0)
            }}
            onClear={() => {
              setLocationId(null)
              setPage(0)
            }}
            getOptionLabel={loc => loc.display ?? loc.name ?? ''}
            filterText={(loc, query) => `${loc.name ?? ''} ${loc.corridor ?? ''}`.toLowerCase().includes(query)}
            placeholder={t('books.locationAria')}
            loading={allLocations.isPending}
            emptyText={t('books.fLocationEmpty')}
            className="w-[170px]"
            aria-label={t('books.locationAria')}
          />
          {/* AM15: filtro per tag (combobox con ricerca, azzera la pagina) */}
          <Combobox
            items={tags}
            selected={tags.find(tg => tg.name === tag) ?? null}
            onSelect={tg => {
              setTag(tg.name ?? null)
              setPage(0)
            }}
            onClear={() => {
              setTag(null)
              setPage(0)
            }}
            getOptionLabel={tg => tg.name ?? ''}
            filterText={(tg, query) => (tg.name ?? '').toLowerCase().includes(query)}
            placeholder={t('books.tagFilterPh')}
            loading={allTags.isPending}
            emptyText={t('books.tagFilterEmpty')}
            className="w-[150px]"
            aria-label={t('books.tagFilterAria')}
          />
          <Select
            value={status}
            onChange={e => setStatus(e.target.value as StatusFilter)}
            className="w-[160px]"
            aria-label={t('books.statusFilterAria')}
          >
            <option value="ALL">{t('books.statusAll')}</option>
            <option value="AVAILABLE">{t('common.status.available')}</option>
            <option value="CHECKED_OUT">{t('common.status.checkedOut')}</option>
          </Select>
        </div>
        {/* AM10: export/import CSV della tabella */}
        <CsvToolbar table="books" importable />
        <Button onClick={() => setEditor({ mode: 'create' })}>
          <IconPlus size={14} /> {t('books.newBook')}
        </Button>
      </div>

      <div className="overflow-x-auto">
        <Table>
          <THead>
            <Tr>
              <Th className="w-14 hidden mob:table-cell">{t('common.id')}</Th>
              <SortableTh label={t('books.thTitle')} field="title" sort={sort} onSort={cycleSort} />
              <SortableTh label={t('books.thAuthor')} field="author" sort={sort} onSort={cycleSort} />
              <Th className="hidden mob:table-cell">{t('books.thIsbn')}</Th>
              <Th className="hidden mob:table-cell">{t('books.thGenre')}</Th>
              <Th className="hidden mob:table-cell">{t('books.thDescription')}</Th>
              <Th className="hidden mob:table-cell">{t('books.thLanguage')}</Th>
              {/* AM7: colonna Posizione (display composto, "—" se il libro non ce l'ha) */}
              <Th className="hidden mob:table-cell">{t('books.thLocation')}</Th>
              {/* AM15: colonna Tag (badge per ogni tag, "—" se il libro non ne ha) */}
              <Th className="hidden mob:table-cell">{t('books.thTags')}</Th>
              <SortableTh label={t('books.thPublished')} field="publishedDate" sort={sort} onSort={cycleSort} className="hidden mob:table-cell" />
              <Th className="hidden mob:table-cell">{t('books.thCopies')}</Th>
              <SortableTh label={t('books.thStatus')} field="status" sort={sort} onSort={cycleSort} />
              <Th className="w-[110px]" />
            </Tr>
          </THead>
          <TBody>
            {isPending ? (
              <EmptyRow message={t('common.loading')} />
            ) : rows.length === 0 ? (
              <EmptyRow message={t('books.empty')} />
            ) : (
              rows.map(book => (
                <Tr key={book.id}>
                  <Td className="mono w-14 hidden mob:table-cell">#{book.id}</Td>
                  <Td className="font-semibold">{book.title ?? '—'}</Td>
                  <Td>{book.author ?? '—'}</Td>
                  <Td className="mono hidden mob:table-cell">{book.isbn ?? '—'}</Td>
                  <Td className="hidden mob:table-cell">{book.genre ?? '—'}</Td>
                  <Td
                    className="max-w-[220px] hidden mob:table-cell"
                    title={book.description ?? undefined}
                  >
                    <span className="block truncate">{book.description ?? '—'}</span>
                  </Td>
                  <Td className="hidden mob:table-cell">{book.language ?? '—'}</Td>
                  {/* AM7: posizione del libro ("—" se non assegnata) */}
                  <Td className="hidden mob:table-cell">{book.locationName ?? '—'}</Td>
                  {/* AM15: tag del libro (badge per ogni nome, "—" se non ce ne sono) */}
                  <Td className="hidden mob:table-cell">
                    {book.tags && book.tags.length > 0 ? (
                      <div className="flex flex-wrap gap-1">
                        {book.tags.map(name => (
                          <Badge key={name} variant="blue">{name}</Badge>
                        ))}
                      </div>
                    ) : (
                      '—'
                    )}
                  </Td>
                  <Td className="mono hidden mob:table-cell">{fmtDate(book.publishedDate, lang)}</Td>
                  <Td className="mono hidden mob:table-cell">{book.availableCopies}/{book.copies}</Td>
                  <Td>
                    <BookStatusBadge book={book} />
                  </Td>
                  <Td className="text-right">
                    <div className="flex justify-end gap-1.5">
                      <Button
                        variant="outline"
                        size="sm"
                        title={t('common.edit')}
                        onClick={() => setEditor({ mode: 'edit', book })}
                      >
                        <IconPencil size={13} /> <span className="hidden mob:inline">{t('common.edit')}</span>
                      </Button>
                      <Button variant="ghost" size="sm" title={t('common.delete')} onClick={() => setDeleting(book)}>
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

      {/* Dialog create/edit */}
      <Dialog open={editor !== null} onClose={() => setEditor(null)}>
        <DialogHead title={editor?.mode === 'edit' ? t('books.editDialog') : t('books.newBook')} onClose={() => setEditor(null)} />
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
                    isEdit ? t('books.updatedToast') : t('books.createdToast'),
                    isEdit
                      ? t('books.updatedMsg', { title: payload.title })
                      : t('books.createdMsg', { title: payload.title })
                  )
                  setEditor(null)
                },
                onError: (e: unknown) => toast(t('common.error'), errMsg(e, t('common.unexpected')), 'error')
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
            {t('common.cancel')}
          </Button>
          <Button disabled={saving} onClick={() => formRef.current?.submit()}>
            {editor?.mode === 'edit' ? t('books.save') : t('books.add')}
          </Button>
        </DialogFoot>
      </Dialog>

      {/* Conferma delete (danger) */}
      <Dialog open={deleting !== null} onClose={() => setDeleting(null)} danger>
        <DialogHead title={t('books.deleteTitle')} danger onClose={() => setDeleting(null)} />
        <DialogBody>
          <p className="text-[13.5px]">
            {t('books.deleteBodyStart')}
            <b>«{deleting?.title}»</b>
            {deleting?.author ? t('books.deleteBodyBy', { author: deleting.author }) : ''}
            {t('books.deleteBodyEnd')}
          </p>
        </DialogBody>
        <DialogFoot>
          <Button variant="outline" onClick={() => setDeleting(null)}>
            {t('common.cancel')}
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
                  toast(t('books.deletedToast'), t('books.deletedMsg', { title: book.title ?? '—' }))
                },
                onError: e => {
                  const err = e as ApiError
                  if (err.status === 400) {
                    toast(t('common.impossibleDelete'), err.message, 'error')
                  } else if (err.status === 404) {
                    setDeleting(null)
                    toast(t('books.notFoundToast'), t('books.notFoundMsg'), 'error')
                  } else {
                    toast(t('common.error'), errMsg(e, t('common.unexpected')), 'error')
                  }
                }
              })
            }}
          >
            {mutations.remove.isPending ? t('common.deleting') : t('common.delete')}
          </Button>
        </DialogFoot>
      </Dialog>
    </div>
  )
}

function BookStatusBadge({ book }: { book: Book }) {
  const { t } = useI18n()
  return book.status === 'CHECKED_OUT' ? (
    <Badge variant="amber">{t('common.status.checkedOut')}</Badge>
  ) : (
    <Badge variant="green">{t('common.status.available')}</Badge>
  )
}

/** Form libro: create/edit (lo stato non è modificabile: gestito dai prestiti). */
const BookForm = forwardRef<BookFormHandle, { initial?: Book; onSubmit: (payload: BookReq) => void }>(
  function BookForm({ initial, onSubmit }, ref) {
    const { t } = useI18n()
    const { toast } = useToast()
    // AM7: posizioni per il combobox del form (stessa query cache della pagina)
    const allLocations = useAllLocations()
    // AM15: tag esistenti per i suggerimenti del campo chip + creazione via API
    const allTags = useAllTags()
    const tagMutations = useTagMutations()
    const [title, setTitle] = useState(initial?.title ?? '')
    const [author, setAuthor] = useState(initial?.author ?? '')
    const [isbn, setIsbn] = useState(initial?.isbn ?? '')
    const [genre, setGenre] = useState(initial?.genre ?? '')
    const [publishedDate, setPublishedDate] = useState(initial?.publishedDate ?? '')
    // FE7: copie (≥ 1); vuoto → default API (1 al create, invariata all'edit)
    const [copies, setCopies] = useState(initial?.copies ? String(initial.copies) : '')
    // FE8: lingua (es. "Italiano", "English"); vuoto → nessuna lingua
    const [language, setLanguage] = useState(initial?.language ?? '')
    // AM6: descrizione (riassunto/recensione); vuoto → nessuna descrizione
    const [description, setDescription] = useState(initial?.description ?? '')
    // AM7: posizione (null → nessuna posizione)
    const [locId, setLocId] = useState<number | null>(initial?.locationId ?? null)
    // AM15: tag (nomi normalizzati in minuscolo; vuoto → nessun tag)
    const [tags, setTags] = useState<string[]>(initial?.tags ?? [])

    useImperativeHandle(ref, () => ({
      submit() {
        const tt = title.trim()
        const a = author.trim()
        if (!tt || !a) {
          toast(t('common.missingData'), t('books.fMissingMsg'), 'error')
          return
        }
        const c = copies.trim() ? Number.parseInt(copies, 10) : undefined
        if (c !== undefined && (!Number.isInteger(c) || c < 1)) {
          toast(t('books.fInvalidCopiesTitle'), t('books.fInvalidCopiesMsg'), 'error')
          return
        }
        onSubmit({
          title: tt,
          author: a,
          isbn: isbn.trim() || undefined,
          genre: genre.trim() || undefined,
          language: language.trim() || undefined,
          description: description.trim() || undefined,
          publishedDate: publishedDate || undefined,
          copies: c,
          // AM7: posizione opzionale (assente → nessuna posizione)
          locationId: locId ?? undefined,
          // AM15: tag (nomi esistenti; i nuovi vengono creati dal campo chip)
          tags: tags.length > 0 ? tags : undefined,
          // l'API imposta lo stato dal request: al create nasce AVAILABLE,
          // all'edit si preserva lo stato attuale (gestito dai prestiti)
          status: initial ? (initial.status ?? 'AVAILABLE') : 'AVAILABLE'
        })
      }
    }))

    return (
      <DialogBody>
        <Field label={t('books.fTitle')} required>
          <Input value={title} onChange={e => setTitle(e.target.value)} placeholder={t('books.fTitlePh')} />
        </Field>
        <Field label={t('books.fAuthor')} required>
          <Input value={author} onChange={e => setAuthor(e.target.value)} placeholder={t('books.fAuthorPh')} />
        </Field>
        <FieldRow>
          <Field label={t('books.fIsbn')}>
            <Input value={isbn} onChange={e => setIsbn(e.target.value)} placeholder="978-…" />
          </Field>
          <Field label={t('books.fGenre')}>
            <Input value={genre} onChange={e => setGenre(e.target.value)} placeholder={t('books.fGenrePh')} />
          </Field>
        </FieldRow>
        <FieldRow>
          <Field label={t('books.fPublished')}>
            <Input type="date" value={publishedDate} onChange={e => setPublishedDate(e.target.value)} />
          </Field>
          <Field label={t('books.fCopies')} hint={t('books.fCopiesHint')}>
            <Input type="number" min={1} step={1} value={copies} onChange={e => setCopies(e.target.value)} placeholder={t('books.fCopiesPh')} />
          </Field>
        </FieldRow>
        <Field label={t('books.fLanguage')} hint={t('books.fLanguageHint')}>
          <Input value={language} onChange={e => setLanguage(e.target.value)} placeholder={t('books.fLanguagePh')} />
        </Field>
        {/* AM6: descrizione (riassunto/recensione, max 4000 caratteri lato API) */}
        <Field label={t('books.fDescription')}>
          <Textarea
            value={description}
            onChange={e => setDescription(e.target.value)}
            placeholder={t('books.fDescriptionPh')}
            rows={3}
            maxLength={4000}
          />
        </Field>
        {/* AM7: posizione (combobox con ricerca; "—" = nessuna posizione) */}
        <Field label={t('books.fLocation')} hint={t('books.fLocationHint')}>
          <Combobox
            items={allLocations.data?.content ?? []}
            selected={(allLocations.data?.content ?? []).find(l => l.id === locId) ?? null}
            onSelect={loc => setLocId(loc.id ?? null)}
            onClear={() => setLocId(null)}
            getOptionLabel={loc => loc.display ?? loc.name ?? ''}
            filterText={(loc, query) => `${loc.name ?? ''} ${loc.corridor ?? ''}`.toLowerCase().includes(query)}
            placeholder={t('books.fLocationPh')}
            loading={allLocations.isPending}
            emptyText={t('books.fLocationEmpty')}
            aria-label={t('books.fLocationAria')}
          />
        </Field>
        {/* AM15: tag (chip; digita un nome e premi Invio per crearne uno nuovo) */}
        <Field label={t('books.fTags')} hint={t('books.fTagsHint')}>
          <TagChips
            value={tags}
            onChange={setTags}
            existing={allTags.data?.content ?? []}
            onCreate={async name => { await tagMutations.create.mutateAsync({ name }) }}
            placeholder={t('books.fTagsPh')}
            emptyText={t('books.fTagsEmpty')}
            loading={allTags.isPending}
            aria-label={t('books.fTagsAria')}
          />
        </Field>
        {initial ? (
          <p className="text-[11.5px] text-muted">{t('books.statusNote')}</p>
        ) : null}
      </DialogBody>
    )
  }
)

function errMsg(e: unknown, fallback: string): string {
  return e instanceof Error ? e.message : fallback
}
