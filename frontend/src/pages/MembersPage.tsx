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
import { useI18n } from '../i18n'
import { useMembers, useMemberMutations, type Member, type MemberReq } from '../hooks/use-members'
import { usePageSize } from '../hooks/use-page-size'
import { Badge } from '../components/ui/badge'
import { Button } from '../components/ui/button'
import { Dialog, DialogBody, DialogFoot, DialogHead, Field, FieldRow } from '../components/ui/dialog'
import { EmptyRow, Table, TBody, Td, Th, THead, Tr } from '../components/ui/table'
import { SortableTh, type SortState } from '../components/ui/sortable-th'
import { Pagination } from '../components/ui/pagination'
import { Input } from '../components/ui/input'
import { Select } from '../components/ui/select'
import { IconPencil, IconPlus, IconSearch, IconTrash } from '../components/icons'
import { CsvToolbar } from '../components/csv-toolbar'

type ActiveFilter = 'ALL' | 'true' | 'false'

/**
 * Pagina Iscritti: tabella paginata, filtri nome/attivo, form create/edit,
 * delete con conferma (400 se prestiti in corso).
 * S48: l'indirizzo di domicilio (street/zipCode/city/province, opzionale) e il
 * flag `active` (attivo/inattivo) si modificano nel form create/edit (PUT).
 * FE10: tutte le stringhe per l'utente vengono dai dizionari i18n (it/en).
 */
export function MembersPage() {
  const { t, lang } = useI18n()
  const { toast } = useToast()
  const mutations = useMemberMutations()
  const formRef = useRef<MemberFormHandle>(null)

  const [nameInput, setNameInput] = useState('')
  const [firstName, setFirstName] = useState('')
  const [active, setActive] = useState<ActiveFilter>('ALL')
  const [sort, setSort] = useState<SortState | null>(null)
  const [page, setPage] = useState(0)
  // Dimensione di pagina condivisa (selettore nella barra di paginazione,
  // persistita in localStorage)
  const { size: pageSize, changeSize } = usePageSize()

  const [editor, setEditor] = useState<{ mode: 'create' } | { mode: 'edit'; member: Member } | null>(null)
  const [deleting, setDeleting] = useState<Member | null>(null)

  // Debounce della ricerca (300 ms), azzera la pagina
  useEffect(() => {
    const timer = setTimeout(() => {
      setFirstName(nameInput.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(timer)
  }, [nameInput])

  // FE6: ciclo asc → desc → nessuno; al cambio di ordine azzera la pagina
  const cycleSort = (field: string) => {
    setPage(0)
    setSort(prev => {
      if (!prev || prev.field !== field) return { field, dir: 'asc' }
      if (prev.dir === 'asc') return { field, dir: 'desc' }
      return null
    })
  }

  const { data, isPending, isError, error } = useMembers({
    firstName: firstName || undefined,
    active: active === 'ALL' ? undefined : active === 'true',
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
  useEffect(() => {
    if (isError) {
      if (!erroredRef.current) {
        toast(t('common.error'), (error as ApiError | undefined)?.message ?? t('members.loadError'), 'error')
        erroredRef.current = true
      }
    } else {
      erroredRef.current = false
    }
  }, [isError, error, toast, t])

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
              value={nameInput}
              onChange={e => setNameInput(e.target.value)}
              placeholder={t('members.searchPlaceholder')}
              className="pl-[34px]"
              aria-label={t('members.searchAria')}
            />
          </div>
          <Select
            value={active}
            onChange={e => {
              setActive(e.target.value as ActiveFilter)
              setPage(0)
            }}
            className="w-[160px]"
            aria-label={t('members.statusFilterAria')}
          >
            <option value="ALL">{t('members.filterAll')}</option>
            <option value="true">{t('members.filterActive')}</option>
            <option value="false">{t('members.filterInactive')}</option>
          </Select>
        </div>
        {/* AM10: export/import CSV della tabella */}
        <CsvToolbar table="members" importable />
        <Button onClick={() => setEditor({ mode: 'create' })}>
          <IconPlus size={14} /> {t('members.newMember')}
        </Button>
      </div>

      <div className="overflow-x-auto">
        <Table>
          <THead>
            <Tr>
              <Th className="w-14 hidden mob:table-cell">{t('common.id')}</Th>
              <SortableTh label={t('members.thName')} field="firstName" sort={sort} onSort={cycleSort} />
              <Th className="hidden mob:table-cell">{t('members.thEmail')}</Th>
              <Th className="hidden mob:table-cell">{t('members.thAddress')}</Th>
              <SortableTh label={t('members.thRegistered')} field="registrationDate" sort={sort} onSort={cycleSort} className="hidden mob:table-cell" />
              <SortableTh label={t('members.thStatus')} field="active" sort={sort} onSort={cycleSort} />
              <Th className="w-[170px]" />
            </Tr>
          </THead>
          <TBody>
            {isPending ? (
              <EmptyRow message={t('common.loading')} />
            ) : rows.length === 0 ? (
              <EmptyRow message={t('members.empty')} />
            ) : (
              rows.map(member => (
                <Tr key={member.id}>
                  <Td className="mono w-14 hidden mob:table-cell">#{member.id}</Td>
                  <Td className="font-semibold">
                    {member.firstName} {member.lastName}
                  </Td>
                  <Td className="hidden mob:table-cell">{member.email ?? '—'}</Td>
                  <Td className="hidden mob:table-cell">{addressOf(member) || '—'}</Td>
                  <Td className="mono hidden mob:table-cell">{fmtDate(member.registrationDate, lang)}</Td>
                  <Td>
                    <Badge variant={member.active ? 'green' : 'slate'}>
                      {member.active ? t('common.status.active') : t('common.status.inactive')}
                    </Badge>
                  </Td>
                  <Td className="text-right">
                    <div className="flex justify-end gap-1.5">
                      <Button
                        variant="outline"
                        size="sm"
                        title={t('common.edit')}
                        onClick={() => setEditor({ mode: 'edit', member })}
                      >
                        <IconPencil size={13} /> <span className="hidden mob:inline">{t('common.edit')}</span>
                      </Button>
                      <Button variant="ghost" size="sm" title={t('common.delete')} onClick={() => setDeleting(member)}>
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
        <DialogHead
          title={editor?.mode === 'edit' ? t('members.editDialog') : t('members.newMember')}
          onClose={() => setEditor(null)}
        />
        {editor ? (
          <MemberForm
            key={editor.mode === 'edit' ? editor.member.id : 'new'}
            ref={formRef}
            initial={editor.mode === 'edit' ? editor.member : undefined}
            onSubmit={payload => {
              const isEdit = editor.mode === 'edit'
              const name = `${payload.firstName} ${payload.lastName}`
              const opts = {
                onSuccess: () => {
                  toast(
                    isEdit ? t('members.updatedToast') : t('members.createdToast'),
                    isEdit ? t('members.updatedMsg', { name }) : t('members.createdMsg', { name })
                  )
                  setEditor(null)
                },
                onError: (e: unknown) => toast(t('common.error'), errMsg(e, t('common.unexpected')), 'error')
              }
              if (isEdit && editor.member.id !== undefined) {
                mutations.update.mutate({ id: editor.member.id, member: payload }, opts)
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
            {editor?.mode === 'edit' ? t('members.save') : t('members.register')}
          </Button>
        </DialogFoot>
      </Dialog>

      {/* Conferma delete (danger) */}
      <Dialog open={deleting !== null} onClose={() => setDeleting(null)} danger>
        <DialogHead title={t('members.deleteTitle')} danger onClose={() => setDeleting(null)} />
        <DialogBody>
          <p className="text-[13.5px]">
            {t('members.deleteBodyStart')}
            <b>{deleting?.firstName} {deleting?.lastName}</b>
            {t('members.deleteBodyEnd')}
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
              const member = deleting
              if (!member?.id) return
              mutations.remove.mutate(member.id, {
                onSuccess: () => {
                  setDeleting(null)
                  toast(t('members.deletedToast'), t('members.deletedMsg', { name: `${member.firstName} ${member.lastName}` }))
                },
                onError: e => {
                  const err = e as ApiError
                  if (err.status === 400) {
                    toast(t('common.impossibleDelete'), err.message, 'error')
                  } else if (err.status === 404) {
                    setDeleting(null)
                    toast(t('members.notFoundToast'), t('members.notFoundMsg'), 'error')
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

export interface MemberFormHandle {
  submit: () => void
}

/**
 * S48: display composto dell'indirizzo di domicilio; "" se non specificato.
 * Es. "Via Roma 1, 00100 Roma (RM)".
 */
function addressOf(member: Member): string {
  const place = [member.city, member.province ? `(${member.province})` : null]
    .filter(Boolean)
    .join(' ')
  if (member.street) {
    const zip = member.zipCode ? member.zipCode + ' ' : ''
    return place ? `${member.street}, ${zip}${place}` : member.street
  }
  return member.zipCode && place ? `${member.zipCode} ${place}` : place
}

/** Form iscritto: create/edit (nome, cognome, email, telefono, indirizzo di domicilio, stato attivo). */
const MemberForm = forwardRef<MemberFormHandle, { initial?: Member; onSubmit: (payload: MemberReq) => void }>(
  function MemberForm({ initial, onSubmit }, ref) {
    const { t } = useI18n()
    const { toast } = useToast()
    const [firstName, setFirstName] = useState(initial?.firstName ?? '')
    const [lastName, setLastName] = useState(initial?.lastName ?? '')
    const [email, setEmail] = useState(initial?.email ?? '')
    const [phone, setPhone] = useState(initial?.phone ?? '')
    // S48: indirizzo di domicilio (opzionale) e flag attivo/inattivo
    const [street, setStreet] = useState(initial?.street ?? '')
    const [zipCode, setZipCode] = useState(initial?.zipCode ?? '')
    const [city, setCity] = useState(initial?.city ?? '')
    const [province, setProvince] = useState(initial?.province ?? '')
    const [status, setStatus] = useState(initial ? (initial.active ? 'true' : 'false') : 'true')

    useImperativeHandle(ref, () => ({
      submit() {
        const fn = firstName.trim()
        const ln = lastName.trim()
        const em = email.trim()
        if (!fn || !ln || !em) {
          toast(t('common.missingData'), t('members.fMissingMsg'), 'error')
          return
        }
        if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(em)) {
          toast(t('members.fInvalidEmailTitle'), t('members.fInvalidEmailMsg'), 'error')
          return
        }
        onSubmit({
          firstName: fn,
          lastName: ln,
          email: em,
          phone: phone.trim() || undefined,
          street: street.trim() || undefined,
          zipCode: zipCode.trim() || undefined,
          city: city.trim() || undefined,
          province: province.trim() || undefined,
          active: status === 'true'
        })
      }
    }))

    return (
      <DialogBody>
        <FieldRow>
          <Field label={t('members.fName')} required>
            <Input value={firstName} onChange={e => setFirstName(e.target.value)} />
          </Field>
          <Field label={t('members.fLastName')} required>
            <Input value={lastName} onChange={e => setLastName(e.target.value)} />
          </Field>
        </FieldRow>
        <Field label={t('members.fEmail')} required>
          <Input
            type="email"
            value={email}
            onChange={e => setEmail(e.target.value)}
            placeholder={t('members.fEmailPh')}
          />
        </Field>
        <Field label={t('members.fPhone')}>
          <Input value={phone} onChange={e => setPhone(e.target.value)} placeholder={t('members.fPhonePh')} />
        </Field>
        <Field label={t('members.fStatus')}>
          <Select value={status} onChange={e => setStatus(e.target.value)}>
            <option value="true">{t('common.status.active')}</option>
            <option value="false">{t('common.status.inactive')}</option>
          </Select>
        </Field>
        <p className="mt-2 border-t border-line pt-3 text-[11.5px] font-semibold uppercase tracking-wide text-faint">
          {t('members.fAddressTitle')}
        </p>
        <Field label={t('members.fStreet')}>
          <Input value={street} onChange={e => setStreet(e.target.value)} placeholder={t('members.fStreetPh')} />
        </Field>
        <FieldRow>
          <Field label={t('members.fZip')}>
            <Input value={zipCode} onChange={e => setZipCode(e.target.value)} placeholder={t('members.fZipPh')} />
          </Field>
          <Field label={t('members.fCity')}>
            <Input value={city} onChange={e => setCity(e.target.value)} placeholder={t('members.fCityPh')} />
          </Field>
        </FieldRow>
        <Field label={t('members.fProvince')}>
          <Input value={province} onChange={e => setProvince(e.target.value)} placeholder={t('members.fProvincePh')} />
        </Field>
      </DialogBody>
    )
  }
)

function errMsg(e: unknown, fallback: string): string {
  return e instanceof Error ? e.message : fallback
}
