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
import { useMembers, useMemberMutations, MEMBER_PAGE_SIZE, type Member, type MemberReq } from '../hooks/use-members'
import { Badge } from '../components/ui/badge'
import { Button } from '../components/ui/button'
import { Dialog, DialogBody, DialogFoot, DialogHead, Field, FieldRow } from '../components/ui/dialog'
import { EmptyRow, Table, TBody, Td, Th, THead, Tr } from '../components/ui/table'
import { SortableTh, type SortState } from '../components/ui/sortable-th'
import { Pagination } from '../components/ui/pagination'
import { Input } from '../components/ui/input'
import { Select } from '../components/ui/select'
import { IconPencil, IconPlus, IconSearch, IconTrash } from '../components/icons'

type ActiveFilter = 'ALL' | 'true' | 'false'

/**
 * Pagina Iscritti: tabella paginata, filtri nome/attivo, form create/edit,
 * delete con conferma (400 se prestiti in corso).
 * Nota API v1.0.0: PUT aggiorna nome/cognome/email/telefono; lo stato attivo
 * non è modificabile via API (nato attivo, resta immutato).
 */
export function MembersPage() {
  const { toast } = useToast()
  const mutations = useMemberMutations()
  const formRef = useRef<MemberFormHandle>(null)

  const [nameInput, setNameInput] = useState('')
  const [firstName, setFirstName] = useState('')
  const [active, setActive] = useState<ActiveFilter>('ALL')
  const [sort, setSort] = useState<SortState | null>(null)
  const [page, setPage] = useState(0)

  const [editor, setEditor] = useState<{ mode: 'create' } | { mode: 'edit'; member: Member } | null>(null)
  const [deleting, setDeleting] = useState<Member | null>(null)

  // Debounce della ricerca (300 ms), azzera la pagina
  useEffect(() => {
    const t = setTimeout(() => {
      setFirstName(nameInput.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(t)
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
    size: MEMBER_PAGE_SIZE
  })

  const totalPages = Math.max(1, data?.totalPages ?? 1)
  const current = Math.min(page, totalPages - 1)
  const rows = data?.content ?? []
  const from = rows.length ? current * MEMBER_PAGE_SIZE + 1 : 0
  const to = current * MEMBER_PAGE_SIZE + rows.length

  const erroredRef = useRef(false)
  useEffect(() => {
    if (isError) {
      if (!erroredRef.current) {
        toast('Errore', (error as ApiError | undefined)?.message ?? 'Impossibile caricare gli iscritti.', 'error')
        erroredRef.current = true
      }
    } else {
      erroredRef.current = false
    }
  }, [isError, error, toast])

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
              placeholder="Cerca per nome…"
              className="pl-[34px]"
              aria-label="Cerca per nome"
            />
          </div>
          <Select
            value={active}
            onChange={e => {
              setActive(e.target.value as ActiveFilter)
              setPage(0)
            }}
            className="w-[160px]"
            aria-label="Filtra per stato"
          >
            <option value="ALL">Tutti</option>
            <option value="true">Attivi</option>
            <option value="false">Inattivi</option>
          </Select>
        </div>
        <Button onClick={() => setEditor({ mode: 'create' })}>
          <IconPlus size={14} /> Nuovo iscritto
        </Button>
      </div>

      <div className="overflow-x-auto">
        <Table>
          <THead>
            <Tr>
              <Th className="w-14 hidden mob:table-cell">ID</Th>
              <SortableTh label="Nome" field="firstName" sort={sort} onSort={cycleSort} />
              <Th className="hidden mob:table-cell">Email</Th>
              <SortableTh label="Registrato" field="registrationDate" sort={sort} onSort={cycleSort} className="hidden mob:table-cell" />
              <SortableTh label="Stato" field="active" sort={sort} onSort={cycleSort} />
              <Th className="w-[170px]" />
            </Tr>
          </THead>
          <TBody>
            {isPending ? (
              <EmptyRow message="Caricamento…" />
            ) : rows.length === 0 ? (
              <EmptyRow message="Nessun iscritto corrisponde ai filtri" />
            ) : (
              rows.map(member => (
                <Tr key={member.id}>
                  <Td className="mono w-14 hidden mob:table-cell">#{member.id}</Td>
                  <Td className="font-semibold">
                    {member.firstName} {member.lastName}
                  </Td>
                  <Td className="hidden mob:table-cell">{member.email ?? '—'}</Td>
                  <Td className="mono hidden mob:table-cell">{fmtDate(member.registrationDate)}</Td>
                  <Td>
                    <Badge variant={member.active ? 'green' : 'slate'}>
                      {member.active ? 'Attivo' : 'Inattivo'}
                    </Badge>
                  </Td>
                  <Td className="text-right">
                    <div className="flex justify-end gap-1.5">
                      <Button
                        variant="outline"
                        size="sm"
                        title="Modifica"
                        onClick={() => setEditor({ mode: 'edit', member })}
                      >
                        <IconPencil size={13} /> <span className="hidden mob:inline">Modifica</span>
                      </Button>
                      <Button variant="ghost" size="sm" title="Elimina" onClick={() => setDeleting(member)}>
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
      />

      {/* Dialog create/edit */}
      <Dialog open={editor !== null} onClose={() => setEditor(null)}>
        <DialogHead
          title={editor?.mode === 'edit' ? 'Modifica iscritto' : 'Nuovo iscritto'}
          onClose={() => setEditor(null)}
        />
        {editor ? (
          <MemberForm
            key={editor.mode === 'edit' ? editor.member.id : 'new'}
            ref={formRef}
            initial={editor.mode === 'edit' ? editor.member : undefined}
            onSubmit={payload => {
              const isEdit = editor.mode === 'edit'
              const opts = {
                onSuccess: () => {
                  toast(
                    isEdit ? 'Iscritto aggiornato' : 'Iscritto registrato',
                    `${payload.firstName} ${payload.lastName}${isEdit ? ' modificato.' : ' è attivo (data di oggi).'}`
                  )
                  setEditor(null)
                },
                onError: (e: unknown) => toast('Errore', errMsg(e), 'error')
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
            Annulla
          </Button>
          <Button disabled={saving} onClick={() => formRef.current?.submit()}>
            {editor?.mode === 'edit' ? 'Salva' : 'Registra'}
          </Button>
        </DialogFoot>
      </Dialog>

      {/* Conferma delete (danger) */}
      <Dialog open={deleting !== null} onClose={() => setDeleting(null)} danger>
        <DialogHead title="Eliminare l'iscritto?" danger onClose={() => setDeleting(null)} />
        <DialogBody>
          <p className="text-[13.5px]">
            Stai per eliminare <b>{deleting?.firstName} {deleting?.lastName}</b>. Questa azione non può essere
            annullata.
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
              const member = deleting
              if (!member?.id) return
              mutations.remove.mutate(member.id, {
                onSuccess: () => {
                  setDeleting(null)
                  toast('Iscritto eliminato', `${member.firstName} ${member.lastName} rimosso.`)
                },
                onError: e => {
                  const err = e as ApiError
                  if (err.status === 400) {
                    toast('Impossibile eliminare', err.message, 'error')
                  } else if (err.status === 404) {
                    setDeleting(null)
                    toast('Iscritto non trovato', "L'iscritto non esiste più.", 'error')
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

export interface MemberFormHandle {
  submit: () => void
}

/** Form iscritto: create/edit (nome, cognome, email, telefono). */
const MemberForm = forwardRef<MemberFormHandle, { initial?: Member; onSubmit: (payload: MemberReq) => void }>(
  function MemberForm({ initial, onSubmit }, ref) {
    const { toast } = useToast()
    const [firstName, setFirstName] = useState(initial?.firstName ?? '')
    const [lastName, setLastName] = useState(initial?.lastName ?? '')
    const [email, setEmail] = useState(initial?.email ?? '')
    const [phone, setPhone] = useState(initial?.phone ?? '')

    useImperativeHandle(ref, () => ({
      submit() {
        const fn = firstName.trim()
        const ln = lastName.trim()
        const em = email.trim()
        if (!fn || !ln || !em) {
          toast('Dati mancanti', 'Nome, cognome ed email sono obbligatori (validazione 400).', 'error')
          return
        }
        if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(em)) {
          toast('Email non valida', 'Formato email non corretto (validazione 400).', 'error')
          return
        }
        onSubmit({
          firstName: fn,
          lastName: ln,
          email: em,
          phone: phone.trim() || undefined
        })
      }
    }))

    return (
      <DialogBody>
        <FieldRow>
          <Field label="Nome" required>
            <Input value={firstName} onChange={e => setFirstName(e.target.value)} />
          </Field>
          <Field label="Cognome" required>
            <Input value={lastName} onChange={e => setLastName(e.target.value)} />
          </Field>
        </FieldRow>
        <Field label="Email" required>
          <Input
            type="email"
            value={email}
            onChange={e => setEmail(e.target.value)}
            placeholder="nome.cognome@esempio.it"
          />
        </Field>
        <Field label="Telefono">
          <Input value={phone} onChange={e => setPhone(e.target.value)} placeholder="+39 …" />
        </Field>
      </DialogBody>
    )
  }
)

function errMsg(e: unknown): string {
  return e instanceof Error ? e.message : 'Errore imprevisto'
}
