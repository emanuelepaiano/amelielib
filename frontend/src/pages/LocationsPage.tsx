import {
  forwardRef,
  useEffect,
  useImperativeHandle,
  useRef,
  useState
} from 'react'
import { ApiError } from '../lib/api'
import { useToast } from '../lib/toast'
import { useI18n } from '../i18n'
import { useLocations, useLocationMutations, type Location, type LocationReq } from '../hooks/use-locations'
import { usePageSize } from '../hooks/use-page-size'
import { Button } from '../components/ui/button'
import { Dialog, DialogBody, DialogFoot, DialogHead, Field } from '../components/ui/dialog'
import { EmptyRow, Table, TBody, Td, Th, THead, Tr } from '../components/ui/table'
import { Pagination } from '../components/ui/pagination'
import { Input } from '../components/ui/input'
import { IconPencil, IconPlus, IconSearch, IconTrash } from '../components/icons'

export interface LocationFormHandle {
  submit: () => void
}

/**
 * AM7: pagina Posizioni — CRUD delle posizioni dei libri (scaffali/corridoi).
 * Ricerca `q` debounced (300 ms) su nome o corridio; delete con conferma
 * (400 se ci sono libri posizionati). Visibile a entrambi i ruoli.
 * FE10: tutte le stringhe per l'utente vengono dai dizionari i18n (it/en).
 */
export function LocationsPage() {
  const { t } = useI18n()
  const { toast } = useToast()
  const mutations = useLocationMutations()
  const formRef = useRef<LocationFormHandle>(null)

  const [qInput, setQInput] = useState('')
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  // Dimensione di pagina condivisa (selettore nella barra di paginazione,
  // persistita in localStorage)
  const { size: pageSize, changeSize } = usePageSize()

  const [editor, setEditor] = useState<{ mode: 'create' } | { mode: 'edit'; location: Location } | null>(null)
  const [deleting, setDeleting] = useState<Location | null>(null)

  // Debounce della ricerca (300 ms), azzera la pagina
  useEffect(() => {
    const timer = setTimeout(() => {
      setQ(qInput.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(timer)
  }, [qInput])

  const { data, isPending, isError, error } = useLocations({
    q: q || undefined,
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
        toast(t('common.error'), (error as ApiError | undefined)?.message ?? t('locations.loadError'), 'error')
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
              value={qInput}
              onChange={e => setQInput(e.target.value)}
              placeholder={t('locations.searchPlaceholder')}
              className="pl-[34px]"
              aria-label={t('locations.searchAria')}
            />
          </div>
        </div>
        <Button onClick={() => setEditor({ mode: 'create' })}>
          <IconPlus size={14} /> {t('locations.newLocation')}
        </Button>
      </div>

      <div className="overflow-x-auto">
        <Table>
          <THead>
            <Tr>
              <Th className="w-14 hidden mob:table-cell">{t('common.id')}</Th>
              <Th className="hidden mob:table-cell">{t('locations.thCorridor')}</Th>
              <Th>{t('locations.thName')}</Th>
              <Th className="w-[110px]" />
            </Tr>
          </THead>
          <TBody>
            {isPending ? (
              <EmptyRow message={t('common.loading')} />
            ) : rows.length === 0 ? (
              <EmptyRow message={t('locations.empty')} />
            ) : (
              rows.map(location => (
                <Tr key={location.id}>
                  <Td className="mono w-14 hidden mob:table-cell">#{location.id}</Td>
                  <Td className="hidden mob:table-cell">{location.corridor ?? '—'}</Td>
                  <Td className="font-semibold">{location.name}</Td>
                  <Td className="text-right">
                    <div className="flex justify-end gap-1.5">
                      <Button
                        variant="outline"
                        size="sm"
                        title={t('common.edit')}
                        onClick={() => setEditor({ mode: 'edit', location })}
                      >
                        <IconPencil size={13} /> <span className="hidden mob:inline">{t('common.edit')}</span>
                      </Button>
                      <Button variant="ghost" size="sm" title={t('common.delete')} onClick={() => setDeleting(location)}>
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
        <DialogHead title={editor?.mode === 'edit' ? t('locations.editDialog') : t('locations.newLocation')} onClose={() => setEditor(null)} />
        {editor ? (
          <LocationForm
            key={editor.mode === 'edit' ? editor.location.id : 'new'}
            ref={formRef}
            initial={editor.mode === 'edit' ? editor.location : undefined}
            onSubmit={payload => {
              const isEdit = editor.mode === 'edit'
              const opts = {
                onSuccess: () => {
                  toast(
                    isEdit ? t('locations.updatedToast') : t('locations.createdToast'),
                    isEdit ? t('locations.updatedMsg', { name: payload.name }) : t('locations.createdMsg', { name: payload.name })
                  )
                  setEditor(null)
                },
                onError: (e: unknown) => toast(t('common.error'), errMsg(e, t('common.unexpected')), 'error')
              }
              if (isEdit && editor.location.id !== undefined) {
                mutations.update.mutate({ id: editor.location.id, location: payload }, opts)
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
            {editor?.mode === 'edit' ? t('locations.save') : t('locations.add')}
          </Button>
        </DialogFoot>
      </Dialog>

      {/* Conferma delete (danger) */}
      <Dialog open={deleting !== null} onClose={() => setDeleting(null)} danger>
        <DialogHead title={t('locations.deleteTitle')} danger onClose={() => setDeleting(null)} />
        <DialogBody>
          <p className="text-[13.5px]">
            {t('locations.deleteBodyStart')}
            <b>«{deleting?.name}»</b>
            {t('locations.deleteBodyEnd')}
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
              const location = deleting
              if (!location?.id) return
              mutations.remove.mutate(location.id, {
                onSuccess: () => {
                  setDeleting(null)
                  toast(t('locations.deletedToast'), t('locations.deletedMsg', { name: location.name ?? '' }))
                },
                onError: e => {
                  const err = e as ApiError
                  if (err.status === 400) {
                    toast(t('common.impossibleDelete'), err.message, 'error')
                  } else if (err.status === 404) {
                    setDeleting(null)
                    toast(t('locations.notFoundToast'), t('locations.notFoundMsg'), 'error')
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

/** Form posizione: create/edit (nome obbligatorio, corridio opzionale). */
const LocationForm = forwardRef<LocationFormHandle, { initial?: Location; onSubmit: (payload: LocationReq) => void }>(
  function LocationForm({ initial, onSubmit }, ref) {
    const { t } = useI18n()
    const { toast } = useToast()
    const [name, setName] = useState(initial?.name ?? '')
    const [corridor, setCorridor] = useState(initial?.corridor ?? '')

    useImperativeHandle(ref, () => ({
      submit() {
        const n = name.trim()
        if (!n) {
          toast(t('common.missingData'), t('locations.fMissingMsg'), 'error')
          return
        }
        onSubmit({
          name: n,
          corridor: corridor.trim() || undefined
        })
      }
    }))

    return (
      <DialogBody>
        <Field label={t('locations.fName')} required>
          <Input value={name} onChange={e => setName(e.target.value)} placeholder={t('locations.fNamePh')} />
        </Field>
        <Field label={t('locations.fCorridor')}>
          <Input value={corridor} onChange={e => setCorridor(e.target.value)} placeholder={t('locations.fCorridorPh')} />
        </Field>
      </DialogBody>
    )
  }
)

function errMsg(e: unknown, fallback: string): string {
  return e instanceof Error ? e.message : fallback
}
