import {
  forwardRef,
  useEffect,
  useImperativeHandle,
  useRef,
  useState
} from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiError } from '../lib/api'
import { cn } from '../lib/cn'
import { useToast } from '../lib/toast'
import { fmtDate } from '../lib/format'
import { useI18n } from '../i18n'
import { useUsers, useUserMutations, USER_PAGE_SIZE, type User, type UserCreateReq, type UserUpdateReq } from '../hooks/use-users'
import { Badge } from '../components/ui/badge'
import { Button } from '../components/ui/button'
import { CheckboxRow, Dialog, DialogBody, DialogFoot, DialogHead, Field } from '../components/ui/dialog'
import { EmptyRow, Table, TBody, Td, THead, Th, Tr } from '../components/ui/table'
import { Pagination } from '../components/ui/pagination'
import { Input } from '../components/ui/input'
import { Select } from '../components/ui/select'
import { IconPencil, IconPlus, IconSearch, IconTrash } from '../components/icons'

/** AM4: tab della pagina Impostazioni. TAM4.3 aggiunge `database` e `avanzate`. */
type SettingsTab = 'users'

type UserRole = 'ADMIN' | 'OPERATOR'

/** Payload del form utente: `UserCreateRequest` al create, `UserUpdateRequest` all'edit. */
type UserFormPayload = UserCreateReq | UserUpdateReq

/**
 * AM4 (TAM4.2): pagina Impostazioni (solo Administrator, guard in App.tsx).
 * Tab **Utenti**: CRUD utenti via `/api/admin/users` (ruolo, reset password,
 * attivo/inattivo, delete con guard ultimo Administrator gestito dall'API).
 * FE10: tutte le stringhe per l'utente vengono dai dizionari i18n (it/en).
 */
export function SettingsPage() {
  const { t, lang } = useI18n()
  const { toast } = useToast()
  const navigate = useNavigate()
  const mutations = useUserMutations()
  const formRef = useRef<UserFormHandle>(null)

  const [tab, setTab] = useState<SettingsTab>('users')
  const [qInput, setQInput] = useState('')
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)

  const [editor, setEditor] = useState<{ mode: 'create' } | { mode: 'edit'; user: User } | null>(null)
  const [deleting, setDeleting] = useState<User | null>(null)

  // Debounce della ricerca (300 ms), azzera la pagina
  useEffect(() => {
    const timer = setTimeout(() => {
      setQ(qInput.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(timer)
  }, [qInput])

  const { data, isPending, isError, error } = useUsers({
    q: q || undefined,
    page,
    size: USER_PAGE_SIZE
  })

  const totalPages = Math.max(1, data?.totalPages ?? 1)
  const current = Math.min(page, totalPages - 1)
  const rows = data?.content ?? []
  const from = rows.length ? current * USER_PAGE_SIZE + 1 : 0
  const to = current * USER_PAGE_SIZE + rows.length

  // AM4 (TAM4.1): 403 (ruolo cambiato lato API) → toast + redirect alla dashboard.
  const erroredRef = useRef(false)
  useEffect(() => {
    if (isError) {
      if (!erroredRef.current) {
        const err = error as ApiError | undefined
        if (err?.status === 403) {
          toast(t('settings.forbiddenTitle'), t('settings.forbiddenMsg'), 'error')
          navigate('/', { replace: true })
        } else {
          toast(t('common.error'), err?.message ?? t('settings.users.loadError'), 'error')
        }
        erroredRef.current = true
      }
    } else {
      erroredRef.current = false
    }
  }, [isError, error, toast, t, navigate])

  useEffect(() => {
    if (page > totalPages - 1) setPage(totalPages - 1)
  }, [page, totalPages])

  const saving = mutations.create.isPending || mutations.update.isPending

  return (
    <div className="rounded-card border border-line bg-card shadow-card">
      {/* Tab (TAM4.3: + Database e Avanzate) */}
      <div className="flex gap-1 border-b border-line px-[18px] pt-2">
        <button
          type="button"
          onClick={() => setTab('users')}
          className={cn(
            '-mb-px border-b-2 px-3 py-2 text-[13px] font-medium',
            tab === 'users' ? 'border-primary font-semibold text-primary' : 'border-transparent text-muted hover:text-fg'
          )}
        >
          {t('settings.tabUsers')}
        </button>
      </div>

      {tab === 'users' ? (
        <UsersTable
          t={t}
          lang={lang}
          rows={rows}
          isPending={isPending}
          qInput={qInput}
          onQInput={setQInput}
          page={current}
          pages={totalPages}
          from={from}
          to={to}
          total={data?.totalElements ?? 0}
          onPage={setPage}
          onNew={() => setEditor({ mode: 'create' })}
          onEdit={user => setEditor({ mode: 'edit', user })}
          onDelete={user => setDeleting(user)}
        />
      ) : null}

      {/* Dialog create/edit */}
      <Dialog open={editor !== null} onClose={() => setEditor(null)}>
        <DialogHead
          title={editor?.mode === 'edit' ? t('settings.users.editDialog') : t('settings.users.newUser')}
          onClose={() => setEditor(null)}
        />
        {editor ? (
          <UserForm
            key={editor.mode === 'edit' ? editor.user.id : 'new'}
            ref={formRef}
            initial={editor.mode === 'edit' ? editor.user : undefined}
            onSubmit={payload => {
              const isEdit = editor.mode === 'edit'
              const name = isEdit ? editor.user.username ?? '' : (payload as UserCreateReq).username
              const opts = {
                onSuccess: () => {
                  toast(
                    isEdit ? t('settings.users.updatedToast') : t('settings.users.createdToast'),
                    isEdit ? t('settings.users.updatedMsg', { name }) : t('settings.users.createdMsg', { name })
                  )
                  setEditor(null)
                },
                onError: (e: unknown) => toast(t('common.error'), errMsg(e, t('common.unexpected')), 'error')
              }
              if (isEdit && editor.user.id !== undefined) {
                mutations.update.mutate({ id: editor.user.id, user: payload as UserUpdateReq }, opts)
              } else {
                mutations.create.mutate(payload as UserCreateReq, opts)
              }
            }}
          />
        ) : null}
        <DialogFoot>
          <Button variant="outline" onClick={() => setEditor(null)}>
            {t('common.cancel')}
          </Button>
          <Button disabled={saving} onClick={() => formRef.current?.submit()}>
            {editor?.mode === 'edit' ? t('settings.users.save') : t('settings.users.create')}
          </Button>
        </DialogFoot>
      </Dialog>

      {/* Conferma delete (danger) */}
      <Dialog open={deleting !== null} onClose={() => setDeleting(null)} danger>
        <DialogHead title={t('settings.users.deleteTitle')} danger onClose={() => setDeleting(null)} />
        <DialogBody>
          <p className="text-[13.5px]">
            {t('settings.users.deleteBodyStart')}
            <b>{deleting?.username}</b>
            {t('settings.users.deleteBodyEnd')}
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
              const user = deleting
              if (!user?.id) return
              mutations.remove.mutate(user.id, {
                onSuccess: () => {
                  setDeleting(null)
                  toast(t('settings.users.deletedToast'), t('settings.users.deletedMsg', { name: user.username ?? '' }))
                },
                onError: e => {
                  const err = e as ApiError
                  if (err.status === 400) {
                    toast(t('common.impossibleDelete'), err.message, 'error')
                  } else if (err.status === 404) {
                    setDeleting(null)
                    toast(t('settings.users.notFoundToast'), t('settings.users.notFoundMsg'), 'error')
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

export interface UserFormHandle {
  submit: () => void
}

/**
 * Form utente: create (username, password, ruolo) / edit (ruolo, reset
 * password opzionale, attivo/inattivo). In edit il body contiene sempre
 * `role`/`active` (l'API scarta solo il body vuoto) e la password solo se
 * l'amministratore ha inserito un reset.
 */
const UserForm = forwardRef<UserFormHandle, { initial?: User; onSubmit: (payload: UserFormPayload) => void }>(
  function UserForm({ initial, onSubmit }, ref) {
    const { t } = useI18n()
    const { toast } = useToast()
    const [username, setUsername] = useState(initial?.username ?? '')
    const [password, setPassword] = useState('')
    const [role, setRole] = useState<UserRole>(initial?.role ?? 'OPERATOR')
    const [active, setActive] = useState(initial?.active ?? true)

    const isEdit = initial !== undefined

    useImperativeHandle(ref, () => ({
      submit() {
        const u = username.trim()
        const p = password.trim()
        if (!isEdit && (!u || !p)) {
          toast(t('common.missingData'), t('settings.users.fMissingMsg'), 'error')
          return
        }
        if (isEdit) {
          onSubmit({
            role,
            active,
            ...(p ? { password: p } : {})
          })
        } else {
          onSubmit({ username: u, password: p, role })
        }
      }
    }))

    return (
      <DialogBody>
        {!isEdit && (
          <Field label={t('settings.users.fUsername')} required>
            <Input value={username} onChange={e => setUsername(e.target.value)} />
          </Field>
        )}
        <Field
          label={isEdit ? t('settings.users.fResetPassword') : t('settings.users.fPassword')}
          required={!isEdit}
          hint={isEdit ? t('settings.users.fResetPasswordHint') : undefined}
        >
          <Input type="password" value={password} onChange={e => setPassword(e.target.value)} />
        </Field>
        <Field label={t('settings.users.fRole')}>
          <Select value={role} onChange={e => setRole(e.target.value as UserRole)}>
            <option value="ADMIN">{t('settings.users.roleAdmin')}</option>
            <option value="OPERATOR">{t('settings.users.roleOperator')}</option>
          </Select>
        </Field>
        {isEdit && <CheckboxRow checked={active} onChange={setActive} label={t('settings.users.fActiveLabel')} />}
      </DialogBody>
    )
  }
)

/** Tab Utenti: tabella paginata, filtro `q` (debounce nel genitore), azioni edit/delete. */
function UsersTable({
  t,
  lang,
  rows,
  isPending,
  qInput,
  onQInput,
  page,
  pages,
  from,
  to,
  total,
  onPage,
  onNew,
  onEdit,
  onDelete
}: {
  t: ReturnType<typeof useI18n>['t']
  lang: 'it' | 'en'
  rows: User[]
  isPending: boolean
  qInput: string
  onQInput: (v: string) => void
  page: number
  pages: number
  from: number
  to: number
  total: number
  onPage: (p: number) => void
  onNew: () => void
  onEdit: (user: User) => void
  onDelete: (user: User) => void
}) {
  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-line px-[18px] py-3.5">
        <div className="relative flex-1 max-w-[320px] min-w-[200px]">
          <span className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-faint">
            <IconSearch size={15} />
          </span>
          <Input
            value={qInput}
            onChange={e => onQInput(e.target.value)}
            placeholder={t('settings.users.searchPlaceholder')}
            className="pl-[34px]"
            aria-label={t('settings.users.searchAria')}
          />
        </div>
        <Button onClick={onNew}>
          <IconPlus size={14} /> {t('settings.users.newUser')}
        </Button>
      </div>

      <div className="overflow-x-auto">
        <Table>
          <THead>
            <Tr>
              <Th className="w-14 hidden mob:table-cell">{t('common.id')}</Th>
              <Th>{t('settings.users.thUsername')}</Th>
              <Th>{t('settings.users.thRole')}</Th>
              <Th>{t('settings.users.thStatus')}</Th>
              <Th className="hidden mob:table-cell">{t('settings.users.thCreated')}</Th>
              <Th className="w-[170px]" />
            </Tr>
          </THead>
          <TBody>
            {isPending ? (
              <EmptyRow message={t('common.loading')} />
            ) : rows.length === 0 ? (
              <EmptyRow message={t('settings.users.empty')} />
            ) : (
              rows.map(user => (
                <Tr key={user.id}>
                  <Td className="mono w-14 hidden mob:table-cell">#{user.id}</Td>
                  <Td className="font-semibold">{user.username}</Td>
                  <Td>
                    <Badge variant={user.role === 'ADMIN' ? 'blue' : 'slate'}>
                      {user.role === 'ADMIN' ? t('settings.users.roleAdmin') : t('settings.users.roleOperator')}
                    </Badge>
                  </Td>
                  <Td>
                    <Badge variant={user.active ? 'green' : 'slate'}>
                      {user.active ? t('common.status.active') : t('common.status.inactive')}
                    </Badge>
                  </Td>
                  <Td className="mono hidden mob:table-cell">{fmtDate(user.createdAt?.slice(0, 10), lang)}</Td>
                  <Td className="text-right">
                    <div className="flex justify-end gap-1.5">
                      <Button
                        variant="outline"
                        size="sm"
                        title={t('common.edit')}
                        onClick={() => onEdit(user)}
                      >
                        <IconPencil size={13} /> <span className="hidden mob:inline">{t('common.edit')}</span>
                      </Button>
                      <Button variant="ghost" size="sm" title={t('common.delete')} onClick={() => onDelete(user)}>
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
        page={page + 1}
        pages={pages}
        from={from}
        to={to}
        total={total}
        onPage={onPage}
      />
    </>
  )
}

function errMsg(e: unknown, fallback: string): string {
  return e instanceof Error ? e.message : fallback
}
