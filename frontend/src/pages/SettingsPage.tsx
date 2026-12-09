import {
  forwardRef,
  useEffect,
  useImperativeHandle,
  useRef,
  useState,
  type ChangeEvent
} from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiError, api } from '../lib/api'
import { cn } from '../lib/cn'
import { clearSession } from '../lib/auth'
import { downloadJson } from '../lib/download'
import { useToast } from '../lib/toast'
import { fmtDate } from '../lib/format'
import { useI18n, type Lang } from '../i18n'
import type { components } from '../client/types'
import { useUsers, useUserMutations, type User, type UserCreateReq, type UserUpdateReq } from '../hooks/use-users'
import { usePageSize } from '../hooks/use-page-size'
import {
  useDbSettings,
  useSaveDbSettings,
  useAdvanced,
  useSaveAdvanced,
  useRemoveLogo,
  useResetDb,
  DB_TYPES,
  type DbType,
  type DbSettingsReq
} from '../hooks/use-settings'
import { Badge } from '../components/ui/badge'
import { Button } from '../components/ui/button'
import { CheckboxRow, Dialog, DialogBody, DialogFoot, DialogHead, Field, FieldRow } from '../components/ui/dialog'
import { EmptyRow, Table, TBody, Td, THead, Th, Tr } from '../components/ui/table'
import { Pagination } from '../components/ui/pagination'
import { Input } from '../components/ui/input'
import { Select } from '../components/ui/select'
import { IconLibrary, IconPencil, IconPlus, IconSearch, IconTrash } from '../components/icons'

/** AM4 (TAM4.3) + AM5 (TAM5.2): tab della pagina Impostazioni. */
type SettingsTab = 'users' | 'database' | 'advanced' | 'backup'

/** AM5 (TAM5.2): tipi generati da /v3/api-docs per il backup. */
type BackupExport = components['schemas']['BackupExportResponse']
type BackupImportResp = components['schemas']['BackupImportResponse']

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
  // Dimensione di pagina condivisa (selettore nella barra di paginazione,
  // persistita in localStorage)
  const { size: pageSize, changeSize } = usePageSize()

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
    size: pageSize
  })

  const totalPages = Math.max(1, data?.totalPages ?? 1)
  const current = Math.min(page, totalPages - 1)
  const rows = data?.content ?? []
  const from = rows.length ? current * pageSize + 1 : 0
  const to = current * pageSize + rows.length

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
      {/* TAM4.3 + TAM5.2: tab Utenti / Database / Avanzate / Backup */}
      <div className="flex gap-1 border-b border-line px-[18px] pt-2">
        <TabButton active={tab === 'users'} onClick={() => setTab('users')} label={t('settings.tabUsers')} />
        <TabButton active={tab === 'database'} onClick={() => setTab('database')} label={t('settings.tabDatabase')} />
        <TabButton active={tab === 'advanced'} onClick={() => setTab('advanced')} label={t('settings.tabAdvanced')} />
        <TabButton active={tab === 'backup'} onClick={() => setTab('backup')} label={t('settings.tabBackup')} />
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
          size={pageSize}
          onSizeChange={n => {
            changeSize(n)
            setPage(0)
          }}
          onNew={() => setEditor({ mode: 'create' })}
          onEdit={user => setEditor({ mode: 'edit', user })}
          onDelete={user => setDeleting(user)}
        />
      ) : tab === 'database' ? (
        <DatabaseTab />
      ) : tab === 'advanced' ? (
        <AdvancedTab />
      ) : (
        <BackupTab />
      )}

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
  size,
  onSizeChange,
  onNew,
  onEdit,
  onDelete
}: {
  t: ReturnType<typeof useI18n>['t']
  lang: Lang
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
  size: number
  onSizeChange: (n: number) => void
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
        size={size}
        onSizeChange={onSizeChange}
      />
    </>
  )
}

/** Pulsante tab (stesso stile delle tab della pagina Impostazioni). */
function TabButton({ active, onClick, label }: { active: boolean; onClick: () => void; label: string }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={cn(
        '-mb-px border-b-2 px-3 py-2 text-[13px] font-medium',
        active ? 'border-primary font-semibold text-primary' : 'border-transparent text-muted hover:text-fg'
      )}
    >
      {label}
    </button>
  )
}

/** 403 (ruolo cambiato lato API) → toast + redirect alla dashboard (pattern TAM4.1). */
function useForbiddenRedirect(isError: boolean, error: unknown) {
  const { toast } = useToast()
  const { t } = useI18n()
  const navigate = useNavigate()
  const erroredRef = useRef(false)
  useEffect(() => {
    if (isError) {
      if (!erroredRef.current) {
        const err = error as ApiError | undefined
        if (err?.status === 403) {
          toast(t('settings.forbiddenTitle'), t('settings.forbiddenMsg'), 'error')
          navigate('/', { replace: true })
        } else {
          toast(t('common.error'), err?.message ?? t('common.unexpected'), 'error')
        }
        erroredRef.current = true
      }
    } else {
      erroredRef.current = false
    }
  }, [isError, error, toast, t, navigate])
}

/**
 * TAM4.3: tab **Database** — scelta dell'engine (H2/SQLite/Postgres/MySQL) e
 * campi di connessione, salvati in `PUT /api/admin/settings`. Il nuovo engine
 * è attivo dopo il riavvio (avviso visibile). La password torna da GET già
 * mascherata: se non ne inserisci una nuova resta invariata (l'API la mantiene).
 */
function DatabaseTab() {
  const { t } = useI18n()
  const { toast } = useToast()
  const navigate = useNavigate()
  const { data, isPending, isError, error } = useDbSettings()
  const save = useSaveDbSettings()
  const reset = useResetDb()
  useForbiddenRedirect(isError, error)

  // AM11 (TAM11.2): reset del database — doppia conferma (dialog + digitazione "RESET")
  const [resetOpen, setResetOpen] = useState(false)
  const [resetConfirm, setResetConfirm] = useState('')

  const [dbType, setDbType] = useState<DbType>('h2')
  const [host, setHost] = useState('')
  const [port, setPort] = useState('')
  const [name, setName] = useState('')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const loaded = useRef(false)

  // Popola il form una sola volta quando arrivano i dati (mai la password: la API la maschera)
  useEffect(() => {
    if (!data || loaded.current) return
    loaded.current = true
    setDbType((data.dbType as DbType) ?? 'h2')
    setHost(data.host ?? '')
    setPort(data.port != null ? String(data.port) : '')
    setName(data.name ?? '')
    setUsername(data.username ?? '')
  }, [data])

  const isServer = dbType === 'postgres' || dbType === 'mysql'

  function submit() {
    if (isServer && (!name.trim() || !username.trim())) {
      toast(t('settings.db.missingTitle'), t('settings.db.missingMsg'), 'error')
      return
    }
    const req: DbSettingsReq = { dbType }
    if (isServer) {
      req.host = host.trim() || undefined
      req.port = port.trim() ? Number(port) : undefined
      req.name = name.trim()
      req.username = username.trim()
      req.password = password.trim() || undefined
    }
    save.mutate(req, {
      onSuccess: () => toast(t('settings.db.savedToast'), t('settings.db.savedMsg')),
      onError: e => toast(t('common.error'), e instanceof ApiError ? e.message : errMsg(e, t('common.unexpected')), 'error')
    })
  }

  function closeReset() {
    setResetOpen(false)
    setResetConfirm('')
  }

  function doReset() {
    reset.mutate(undefined, {
      onSuccess: () => {
        closeReset()
        toast(t('settings.reset.successToast'), t('settings.reset.successMsg'))
        // AM11: dopo il reset tutte le sessioni sono invalidate lato server
        // (inclusa la corrente): torna alla schermata di login per admin/admin
        clearSession()
        navigate('/login', { replace: true })
      },
      onError: e =>
        toast(t('common.error'), e instanceof ApiError ? e.message : errMsg(e, t('common.unexpected')), 'error')
    })
  }

  if (isPending) {
    return <p className="px-[18px] py-5 text-[13px] text-muted">{t('common.loading')}</p>
  }

  return (
    <div className="px-[18px] py-5">
      <div className="max-w-[560px]">
        <Field label={t('settings.db.engine')} hint={t('settings.db.engineHint')}>
          <Select value={dbType} onChange={e => setDbType(e.target.value as DbType)}>
            {DB_TYPES.map(db => (
              <option key={db} value={db}>
                {db}
              </option>
            ))}
          </Select>
        </Field>
        {isServer ? (
          <>
            <FieldRow>
              <Field label={t('settings.db.host')}>
                <Input value={host} onChange={e => setHost(e.target.value)} aria-label={t('settings.db.host')} />
              </Field>
              <Field label={t('settings.db.port')}>
                <Input
                  type="number"
                  value={port}
                  onChange={e => setPort(e.target.value)}
                  aria-label={t('settings.db.port')}
                />
              </Field>
            </FieldRow>
            <Field label={t('settings.db.name')} required>
              <Input value={name} onChange={e => setName(e.target.value)} aria-label={t('settings.db.name')} />
            </Field>
            <FieldRow>
              <Field label={t('settings.db.username')} required>
                <Input
                  value={username}
                  onChange={e => setUsername(e.target.value)}
                  aria-label={t('settings.db.username')}
                />
              </Field>
              <Field label={t('settings.db.password')} hint={t('settings.db.passwordHint')}>
                <Input
                  type="password"
                  value={password}
                  onChange={e => setPassword(e.target.value)}
                  aria-label={t('settings.db.password')}
                />
              </Field>
            </FieldRow>
          </>
        ) : (
          <Field label={t('settings.db.jdbcUrl')} hint={t('settings.db.jdbcUrlHint')}>
            <div className="mono rounded-lg border border-line bg-bg px-3 py-2 text-[12.5px] text-muted">
              {data?.jdbcUrl ?? '—'}
            </div>
          </Field>
        )}
        <div className="mt-1 flex flex-wrap items-center gap-3">
          <Button disabled={save.isPending} onClick={submit}>
            {t('settings.db.save')}
          </Button>
          <span className="text-[11.5px] text-muted">{t('settings.db.restartWarning')}</span>
        </div>

        {/* AM11 (TAM11.2): zona a rischio — reset del database con conferma esplicita */}
        <div className="mt-6 max-w-[560px] rounded-xl border border-danger-border bg-danger-soft px-4 py-3.5">
          <p className="text-[13px] font-semibold text-danger">{t('settings.reset.title')}</p>
          <p className="mt-1 text-[12.5px] text-muted">{t('settings.reset.desc')}</p>
          <Button variant="danger" className="mt-3" onClick={() => setResetOpen(true)}>
            {t('settings.reset.action')}
          </Button>
        </div>
      </div>

      {/* AM11 (TAM11.2): conferma reset — richiede di digitare "RESET" */}
      <Dialog open={resetOpen} onClose={closeReset} danger>
        <DialogHead title={t('settings.reset.dialogTitle')} danger onClose={closeReset} />
        <DialogBody>
          <p className="text-[13.5px]">{t('settings.reset.dialogBody')}</p>
          <div className="mt-3">
            <Field label={t('settings.reset.confirmLabel')} required>
              <Input
                value={resetConfirm}
                onChange={e => setResetConfirm(e.target.value)}
                placeholder="RESET"
                aria-label={t('settings.reset.confirmLabel')}
              />
            </Field>
          </div>
        </DialogBody>
        <DialogFoot>
          <Button variant="outline" onClick={closeReset}>
            {t('common.cancel')}
          </Button>
          <Button variant="danger" disabled={reset.isPending || resetConfirm !== 'RESET'} onClick={doReset}>
            {reset.isPending ? t('settings.reset.busy') : t('settings.reset.confirmBtn')}
          </Button>
        </DialogFoot>
      </Dialog>
    </div>
  )
}

/**
 * TAM4.3: tab **Avanzate** — durata predefinita del prestito in giorni
 * (`PUT /api/admin/advanced`). Si applica ai check-out senza scadenza esplicita.
 * AM12 (TAM12.2): + separatore di colonne CSV (`csvDelimiter`), usato da
 * export e import CSV.
 * AM13: + identità dell'app — nome, slogan e logo PNG (visualizzati nella
 * sidebar, `GET /api/brand`).
 * UX: form riorganizzato in sezioni container ("Prestiti e CSV" e
 * "Identità dell'app") con il tasto Salva unico in basso.
 */
function AdvancedTab() {
  const { t } = useI18n()
  const { toast } = useToast()
  const { data, isPending, isError, error } = useAdvanced()
  const save = useSaveAdvanced()
  const removeLogo = useRemoveLogo()
  useForbiddenRedirect(isError, error)

  const [days, setDays] = useState('')
  const [delimiter, setDelimiter] = useState(',')
  const [appName, setAppName] = useState('')
  const [tagline, setTagline] = useState('')
  // AM13: data URL del PNG selezionato (inviato solo con Salva)
  const [logo, setLogo] = useState<string | null>(null)
  // AG2: toggle del modulo agent/MCP (stato effettivo, priorità env > file > proprietà)
  const [agentEnabled, setAgentEnabled] = useState(false)
  // AG3: provider LLM per l'assistente AI (compatibile OpenAI).
  // llmApiKey non viene mai popolato dal GET: l'API la restituisce mascherata (pattern AM3).
  const [llmBaseUrl, setLlmBaseUrl] = useState('')
  const [llmApiKey, setLlmApiKey] = useState('')
  const [llmModel, setLlmModel] = useState('')
  // NS1: configurazione SMTP per le notifiche email.
  // smtpPassword non viene mai popolata dal GET (mascherata dall'API); vuota = mantiene la attuale.
  const [smtpHost, setSmtpHost] = useState('')
  const [smtpPort, setSmtpPort] = useState('587')
  const [smtpUsername, setSmtpUsername] = useState('')
  const [smtpPassword, setSmtpPassword] = useState('')
  const [smtpFrom, setSmtpFrom] = useState('')
  const [smtpFromName, setSmtpFromName] = useState('')
  const [smtpUseTls, setSmtpUseTls] = useState(true)
  // OPS4: promemoria email per i prestiti scaduti (job orario, cooldown per iscritto).
  // Disabilitato di default; overdueRemindersEveryDays = cooldown in giorni (default 7).
  const [overdueRemindersEnabled, setOverdueRemindersEnabled] = useState(false)
  const [overdueRemindersEveryDays, setOverdueRemindersEveryDays] = useState('7')
  const logoRef = useRef<HTMLInputElement>(null)
  const loaded = useRef(false)

  useEffect(() => {
    if (!data || loaded.current) return
    loaded.current = true
    setDays(String(data.loanDays ?? 14))
    setDelimiter(data.csvDelimiter ?? ',')
    setAppName(data.appName ?? 'Amelielib')
    setTagline(data.appTagline ?? 'la libreria di amelie')
    setAgentEnabled(data.agentEnabled ?? false)
    // AG3: apiKey non popolata (mascherata dall'API); vuota = mantiene la attuale
    setLlmBaseUrl(data.llmBaseUrl ?? '')
    setLlmModel(data.llmModel ?? '')
    // NS1: configurazione SMTP (password mascherata dall'API; vuota = mantiene la attuale)
    setSmtpHost(data.smtpHost ?? '')
    setSmtpPort(String(data.smtpPort ?? 587))
    setSmtpUsername(data.smtpUsername ?? '')
    setSmtpFrom(data.smtpFrom ?? '')
    setSmtpFromName(data.smtpFromName ?? '')
    setSmtpUseTls(data.smtpUseTls ?? true)
    // OPS4: promemoria prestiti scaduti (default: disabilitato, cooldown 7 giorni)
    setOverdueRemindersEnabled(data.overdueRemindersEnabled ?? false)
    setOverdueRemindersEveryDays(String(data.overdueRemindersEveryDays ?? 7))
  }, [data])

  function onLogoFile(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    e.target.value = '' // consente di selezionare di nuovo lo stesso file
    if (!file) return
    // Validazione client-side (l'API rifà la stessa: PNG, max 256 KB)
    if (file.type !== 'image/png' || file.size > 256 * 1024) {
      toast(t('settings.adv.logoInvalid'))
      return
    }
    const reader = new FileReader()
    reader.onload = () => setLogo(typeof reader.result === 'string' ? reader.result : null)
    reader.readAsDataURL(file)
  }

  function onRemoveLogo() {
    removeLogo.mutate(undefined, {
      onSuccess: () => toast(t('settings.adv.logoRemoved'), t('settings.adv.logoRemovedMsg')),
      onError: e => toast(t('common.error'), e instanceof ApiError ? e.message : errMsg(e, t('common.unexpected')), 'error')
    })
  }

  function submit() {
    const n = Number(days)
    if (!days.trim() || !Number.isInteger(n) || n < 1) {
      toast(t('settings.adv.missingTitle'), t('settings.adv.missingMsg'), 'error')
      return
    }
    if (delimiter.length !== 1 || delimiter === '"' || /\s/.test(delimiter)) {
      toast(t('settings.adv.missingTitle'), t('settings.adv.delimiterMsg'), 'error')
      return
    }
    // OPS4: cooldown promemoria — se presente deve essere un intero ≥ 1 (assente → invariato)
    const overdueDays = Number(overdueRemindersEveryDays)
    if (overdueRemindersEveryDays.trim() && (!Number.isInteger(overdueDays) || overdueDays < 1)) {
      toast(t('settings.adv.missingTitle'), t('settings.adv.missingMsg'), 'error')
      return
    }
    save.mutate(
      {
        loanDays: n,
        csvDelimiter: delimiter,
        ...(appName.trim() ? { appName: appName.trim() } : {}),
        ...(tagline.trim() ? { appTagline: tagline.trim() } : {}),
        ...(logo ? { logo } : {}),
        agentEnabled,
        // AG3: campi LLM inclusi solo se non vuoti (assenti → invariati sul server)
        ...(llmBaseUrl.trim() ? { llmBaseUrl: llmBaseUrl.trim() } : {}),
        ...(llmApiKey.trim() ? { llmApiKey: llmApiKey.trim() } : {}),
        ...(llmModel.trim() ? { llmModel: llmModel.trim() } : {}),
        // NS1: configurazione SMTP — campi inclusi solo se non vuoti
        // (assenti → invariati; smtpPassword vuota → mantiene la attuale)
        ...(smtpHost.trim() ? { smtpHost: smtpHost.trim() } : {}),
        ...(smtpPort.trim() ? { smtpPort: Number(smtpPort) } : {}),
        ...(smtpUsername.trim() ? { smtpUsername: smtpUsername.trim() } : {}),
        ...(smtpPassword.trim() ? { smtpPassword: smtpPassword.trim() } : {}),
        ...(smtpFrom.trim() ? { smtpFrom: smtpFrom.trim() } : {}),
        ...(smtpFromName.trim() ? { smtpFromName: smtpFromName.trim() } : {}),
        smtpUseTls,
        // OPS4: promemoria prestiti scaduti — enabled sempre inviato;
        // everyDays solo se non vuoto e valido (≥ 1), altrimenti invariato
        overdueRemindersEnabled,
        ...(overdueRemindersEveryDays.trim() ? { overdueRemindersEveryDays: overdueDays } : {})
      },
      {
        onSuccess: () => {
          setLogo(null)
          toast(t('settings.adv.savedToast'), t('settings.adv.savedMsg'))
        },
        onError: e => toast(t('common.error'), e instanceof ApiError ? e.message : errMsg(e, t('common.unexpected')), 'error')
      }
    )
  }

  if (isPending) {
    return <p className="px-[18px] py-5 text-[13px] text-muted">{t('common.loading')}</p>
  }

  return (
    <div className="px-[18px] py-5">
      {/* UX: form organizzato in sezioni container, con il tasto Salva unico in basso */}
      <div className="max-w-[420px] space-y-4">
        {/* Sezione: prestiti e CSV (durata predefinita + separatore colonne) */}
        <section className="rounded-xl border border-line bg-background px-4 py-4">
          <h3 className="text-[13px] font-semibold">{t('settings.adv.section.loansCsv')}</h3>
          <div className="mt-3">
            <Field label={t('settings.adv.loanDays')} hint={t('settings.adv.hint')}>
              <Input
                type="number"
                min={1}
                value={days}
                onChange={e => setDays(e.target.value)}
                aria-label={t('settings.adv.loanDays')}
              />
            </Field>
            <Field label={t('settings.adv.csvDelimiter')} hint={t('settings.adv.csvDelimiterHint')}>
              <Select
                value={delimiter}
                onChange={e => setDelimiter(e.target.value)}
                aria-label={t('settings.adv.csvDelimiter')}
              >
                <option value=",">{t('settings.adv.delim.comma')}</option>
                <option value=";">{t('settings.adv.delim.semicolon')}</option>
              </Select>
            </Field>
          </div>
        </section>

        {/* AM13: sezione identità dell'app (nome, slogan, logo PNG) — visibile nella sidebar */}
        <section className="rounded-xl border border-line bg-background px-4 py-4">
          <h3 className="text-[13px] font-semibold">{t('settings.adv.section.identity')}</h3>
          <div className="mt-3">
            <Field label={t('settings.adv.appName')}>
              <Input
                value={appName}
                onChange={e => setAppName(e.target.value)}
                aria-label={t('settings.adv.appName')}
              />
            </Field>
            <Field label={t('settings.adv.appTagline')}>
              <Input
                value={tagline}
                onChange={e => setTagline(e.target.value)}
                aria-label={t('settings.adv.appTagline')}
              />
            </Field>
            <Field label={t('settings.adv.logo')} hint={t('settings.adv.logoHint')}>
              <div className="flex flex-wrap items-center gap-3">
                {data?.logo ? (
                  <img src={data.logo} alt="" className="h-10 w-10 shrink-0 rounded-[9px] object-cover" />
                ) : (
                  <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-[9px] bg-primary text-white">
                    <IconLibrary />
                  </div>
                )}
                <div className="flex flex-wrap gap-1.5">
                  <Button variant="outline" size="sm" onClick={() => logoRef.current?.click()}>
                    {t('settings.adv.logoSelect')}
                  </Button>
                  {data?.logo && (
                    <Button variant="ghost" size="sm" disabled={removeLogo.isPending} onClick={onRemoveLogo}>
                      {t('settings.adv.logoRemove')}
                    </Button>
                  )}
                </div>
                <input
                  ref={logoRef}
                  type="file"
                  accept="image/png"
                  className="hidden"
                  aria-label={t('settings.adv.logoSelect')}
                  onChange={onLogoFile}
                />
              </div>
            </Field>
          </div>
        </section>

        {/* AG2: sezione Agent — toggle del modulo agent/MCP a runtime (senza restart).
            Lo stato mostrato è quello EFFETTIVO (priorità: env AMELIB_AGENT_ENABLED
            > file > proprietà), quindi può differire dal valore salvato. */}
        <section className="rounded-xl border border-line bg-background px-4 py-4">
          <h3 className="text-[13px] font-semibold">{t('settings.adv.section.agent')}</h3>
          <p className="mt-1.5 text-[12.5px] text-muted">{t('settings.adv.agentHint')}</p>
          <div className="mt-3">
            <CheckboxRow
              checked={agentEnabled}
              onChange={setAgentEnabled}
              label={t('settings.adv.agentEnabled')}
            />
            <Field label={t('settings.adv.agentEndpoint')}>
              <code className="block rounded-md bg-muted px-2.5 py-1.5 text-[12.5px]">
                {window.location.origin}/mcp
              </code>
            </Field>
          </div>
        </section>

        {/* AG3: sezione Assistente AI — configurazione del provider LLM
            (compatibile OpenAI: OpenAI, Ollama, LM Studio, vLLM, Groq, OpenRouter).
            Senza configurazione l'assistente resta disabilitato (503).
            La chiave API non viene mai mostrata: vuota = mantiene la attuale. */}
        <section className="rounded-xl border border-line bg-background px-4 py-4">
          <h3 className="text-[13px] font-semibold">{t('settings.adv.section.assistant')}</h3>
          <p className="mt-1.5 text-[12.5px] text-muted">{t('settings.adv.llmHint')}</p>
          <div className="mt-3">
            <Field label={t('settings.adv.llmBaseUrl')} hint={t('settings.adv.llmBaseUrlHint')}>
              <Input
                value={llmBaseUrl}
                onChange={e => setLlmBaseUrl(e.target.value)}
                aria-label={t('settings.adv.llmBaseUrl')}
                placeholder="https://api.openai.com/v1"
              />
            </Field>
            <Field label={t('settings.adv.llmApiKey')} hint={t('settings.adv.llmApiKeyHint')}>
              <Input
                type="password"
                value={llmApiKey}
                onChange={e => setLlmApiKey(e.target.value)}
                aria-label={t('settings.adv.llmApiKey')}
              />
            </Field>
            <Field label={t('settings.adv.llmModel')} hint={t('settings.adv.llmModelHint')}>
              <Input
                value={llmModel}
                onChange={e => setLlmModel(e.target.value)}
                aria-label={t('settings.adv.llmModel')}
                placeholder="gpt-4o-mini"
              />
            </Field>
          </div>
        </section>

        {/* NS1: sezione Email (SMTP) — configurazione SMTP per le notifiche email.
            Senza host o mittente il servizio email resta disabilitato (503).
            La password non viene mai mostrata: vuota = mantiene la attuale. */}
        <section className="rounded-xl border border-line bg-background px-4 py-4">
          <h3 className="text-[13px] font-semibold">{t('settings.adv.section.smtp')}</h3>
          <p className="mt-1.5 text-[12.5px] text-muted">{t('settings.adv.smtpHint')}</p>
          <div className="mt-3">
            <Field label={t('settings.adv.smtpHost')}>
              <Input
                value={smtpHost}
                onChange={e => setSmtpHost(e.target.value)}
                aria-label={t('settings.adv.smtpHost')}
                placeholder="smtp.example.com"
              />
            </Field>
            <Field label={t('settings.adv.smtpPort')}>
              <Input
                type="number"
                min={1}
                max={65535}
                value={smtpPort}
                onChange={e => setSmtpPort(e.target.value)}
                aria-label={t('settings.adv.smtpPort')}
              />
            </Field>
            <Field label={t('settings.adv.smtpUsername')}>
              <Input
                value={smtpUsername}
                onChange={e => setSmtpUsername(e.target.value)}
                aria-label={t('settings.adv.smtpUsername')}
              />
            </Field>
            <Field label={t('settings.adv.smtpPassword')} hint={t('settings.adv.smtpPasswordHint')}>
              <Input
                type="password"
                value={smtpPassword}
                onChange={e => setSmtpPassword(e.target.value)}
                aria-label={t('settings.adv.smtpPassword')}
              />
            </Field>
            <Field label={t('settings.adv.smtpFrom')}>
              <Input
                value={smtpFrom}
                onChange={e => setSmtpFrom(e.target.value)}
                aria-label={t('settings.adv.smtpFrom')}
                placeholder="amelie@example.com"
              />
            </Field>
            <Field label={t('settings.adv.smtpFromName')}>
              <Input
                value={smtpFromName}
                onChange={e => setSmtpFromName(e.target.value)}
                aria-label={t('settings.adv.smtpFromName')}
              />
            </Field>
            <CheckboxRow
              checked={smtpUseTls}
              onChange={setSmtpUseTls}
              label={t('settings.adv.smtpUseTls')}
            />
          </div>
        </section>

        {/* OPS4: sezione Promemoria prestiti scaduti — job orario che invia una email
            ai membri con prestiti in scadenza, con cooldown per iscritto (in giorni).
            Disabilitato di default; richiede la configurazione SMTP (NS1). */}
        <section className="rounded-xl border border-line bg-background px-4 py-4">
          <h3 className="text-[13px] font-semibold">{t('settings.adv.section.overdue')}</h3>
          <p className="mt-1.5 text-[12.5px] text-muted">{t('settings.adv.overdueHint')}</p>
          <div className="mt-3">
            <CheckboxRow
              checked={overdueRemindersEnabled}
              onChange={setOverdueRemindersEnabled}
              label={t('settings.adv.overdueEnabled')}
            />
            <Field label={t('settings.adv.overdueEveryDays')} hint={t('settings.adv.overdueEveryDaysHint')}>
              <Input
                type="number"
                min={1}
                value={overdueRemindersEveryDays}
                onChange={e => setOverdueRemindersEveryDays(e.target.value)}
                aria-label={t('settings.adv.overdueEveryDays')}
              />
            </Field>
          </div>
        </section>

        {/* UX2 (rev.): sezione Documentazione API — la Swagger UI (spec OpenAPI
            generata da springdoc, unica sorgente di verità) si apre in una nuova
            scheda del browser, non in un iframe inline. */}
        <section className="rounded-xl border border-line bg-background px-4 py-4">
          <h3 className="text-[13px] font-semibold">{t('settings.adv.section.docs')}</h3>
          <p className="mt-1.5 text-[12.5px] text-muted">{t('settings.adv.docsHint')}</p>
          <div className="mt-3">
            <Button
              variant="outline"
              size="sm"
              onClick={() => window.open('/swagger-ui.html', '_blank', 'noopener')}
            >
              {t('settings.adv.docsOpen')}
            </Button>
          </div>
        </section>

        {/* Salva unico in fondo alla pagina: valida e invia tutti i campi */}
        <div className="flex items-center gap-3">
          <Button disabled={save.isPending} onClick={submit}>
            {t('settings.adv.save')}
          </Button>
        </div>
      </div>
    </div>
  )
}

/**
 * AM5 (TAM5.2): tab **Backup** — esporta tutti i dati in un file JSON
 * (download client-side da `GET /api/admin/backup/export`) oppure importa
 * un backup (file + dialog di conferma, `POST /api/admin/backup/import`).
 * L'import è atomico lato API: una riga invalida → 400 e nessun dato importato.
 */
function BackupTab() {
  const { t } = useI18n()
  const { toast } = useToast()
  const fileRef = useRef<HTMLInputElement>(null)

  const [exporting, setExporting] = useState(false)
  const [importing, setImporting] = useState(false)
  const [pending, setPending] = useState<{
    data: unknown
    counts: { books: number; members: number; loans: number; users: number }
  } | null>(null)

  async function handleExport() {
    setExporting(true)
    try {
      const data = await api<BackupExport>('/api/admin/backup/export')
      downloadJson(`amelilib-backup-${new Date().toISOString().slice(0, 10)}.json`, data)
      toast(t('settings.backup.exportToast'), t('settings.backup.exportMsg'))
    } catch (e) {
      toast(t('common.error'), e instanceof ApiError ? e.message : errMsg(e, t('common.unexpected')), 'error')
    } finally {
      setExporting(false)
    }
  }

  function handleFile(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    e.target.value = '' // consente di selezionare di nuovo lo stesso file
    if (!file) return
    file
      .text()
      .then(text => {
        let parsed: unknown
        try {
          parsed = JSON.parse(text)
        } catch {
          toast(t('settings.backup.invalidFileTitle'), t('settings.backup.invalidFileMsg'), 'error')
          return
        }
        const counts = backupCounts(parsed)
        if (!counts) {
          toast(t('settings.backup.invalidFileTitle'), t('settings.backup.invalidFileMsg'), 'error')
          return
        }
        setPending({ data: parsed, counts })
      })
      .catch(() => toast(t('settings.backup.invalidFileTitle'), t('settings.backup.invalidFileMsg'), 'error'))
  }

  function handleImport() {
    if (!pending) return
    setImporting(true)
    api<BackupImportResp>('/api/admin/backup/import', {
      method: 'POST',
      body: JSON.stringify(pending.data)
    })
      .then(resp => {
        setPending(null)
        toast(
          t('settings.backup.importSuccessToast'),
          t('settings.backup.importSuccessMsg', {
            books: resp.books ?? 0,
            members: resp.members ?? 0,
            loans: resp.loans ?? 0,
            users: resp.users ?? 0
          })
        )
      })
      .catch(e => {
        // errore → il dialog resta aperto (stesso pattern del dialog Estendi, LE1)
        toast(t('common.error'), e instanceof ApiError ? e.message : errMsg(e, t('common.unexpected')), 'error')
      })
      .finally(() => setImporting(false))
  }

  return (
    <div className="px-[18px] py-5">
      <p className="max-w-[640px] text-[13px] text-muted">{t('settings.backup.desc')}</p>
      <div className="mt-3 flex flex-wrap items-center gap-2">
        <Button disabled={exporting} onClick={handleExport}>
          {exporting ? t('settings.backup.exporting') : t('settings.backup.export')}
        </Button>
        <Button variant="outline" onClick={() => fileRef.current?.click()}>
          {t('settings.backup.import')}
        </Button>
        <input
          ref={fileRef}
          type="file"
          accept=".json,application/json"
          className="hidden"
          aria-label={t('settings.backup.import')}
          onChange={handleFile}
        />
      </div>

      {/* Conferma import */}
      <Dialog open={pending !== null} onClose={() => setPending(null)}>
        <DialogHead title={t('settings.backup.importDialog')} onClose={() => setPending(null)} />
        <DialogBody>
          <p className="text-[13.5px]">
            {t('settings.backup.importBody', {
              books: pending?.counts.books ?? 0,
              members: pending?.counts.members ?? 0,
              loans: pending?.counts.loans ?? 0,
              users: pending?.counts.users ?? 0
            })}
          </p>
        </DialogBody>
        <DialogFoot>
          <Button variant="outline" onClick={() => setPending(null)}>
            {t('common.cancel')}
          </Button>
          <Button disabled={importing} onClick={handleImport}>
            {importing ? t('settings.backup.importing') : t('settings.backup.importConfirm')}
          </Button>
        </DialogFoot>
      </Dialog>
    </div>
  )
}

/** Conteggio righe del backup: restituisce i conteggi se il JSON ha le quattro sezioni (array), altrimenti null. */
function backupCounts(data: unknown): { books: number; members: number; loans: number; users: number } | null {
  if (typeof data !== 'object' || data === null || Array.isArray(data)) return null
  const d = data as Record<string, unknown>
  if (!Array.isArray(d.books) || !Array.isArray(d.members) || !Array.isArray(d.loans) || !Array.isArray(d.users)) {
    return null
  }
  return {
    books: d.books.length,
    members: d.members.length,
    loans: d.loans.length,
    users: d.users.length
  }
}

function errMsg(e: unknown, fallback: string): string {
  return e instanceof Error ? e.message : fallback
}
