import { useRef, useState, type ChangeEvent } from 'react'
import { ApiError } from '../lib/api'
import { getSession } from '../lib/auth'
import { useToast } from '../lib/toast'
import { useI18n } from '../i18n'
import { useChangePassword } from '../hooks/use-change-password'
import { useMe, useRemoveAvatar, useSaveAvatar } from '../hooks/use-me'
import { Avatar } from '../components/avatar'
import { Badge } from '../components/ui/badge'
import { Button } from '../components/ui/button'
import { Field } from '../components/ui/dialog'
import { Input } from '../components/ui/input'

// AV1: i limiti sono gli stessi del backend (PUT /api/auth/avatar)
const AVATAR_TYPES = ['image/png', 'image/jpeg', 'image/webp', 'image/gif']
const MAX_AVATAR_BYTES = 256 * 1024

/**
 * AM4 (TAM4.4): pagina Profilo (tutti i ruoli) — dati della sessione e
 * form di cambio password (POST /api/auth/password, AM2).
 * FE10: tutte le stringhe per l'utente vengono dai dizionari i18n (it/en).
 */
export function ProfilePage() {
  const { t } = useI18n()
  const session = getSession()

  return (
    <div className="grid gap-4 min-[801px]:grid-cols-2">
      <div className="rounded-card border border-line bg-card p-5 shadow-card">
        <h2 className="mb-4 text-[15px] font-bold">{t('profile.title')}</h2>
        <AvatarSection />
        <dl className="mt-4 space-y-3 text-[13.5px]">
          <div className="flex items-center justify-between gap-3">
            <dt className="text-muted">{t('profile.username')}</dt>
            <dd className="font-semibold">{session?.username}</dd>
          </div>
          <div className="flex items-center justify-between gap-3">
            <dt className="text-muted">{t('profile.role')}</dt>
            <dd>
              <Badge variant={session?.role === 'ADMIN' ? 'blue' : 'slate'}>
                {session?.role === 'ADMIN'
                  ? t('settings.users.roleAdmin')
                  : t('settings.users.roleOperator')}
              </Badge>
            </dd>
          </div>
        </dl>
      </div>

      <ChangePasswordForm />
    </div>
  )
}

/**
 * AV1: avatar dell'utente corrente — visualizzazione (immagine o iniziale),
 * caricamento con validazione client (tipo/dimensione) e rimozione.
 */
function AvatarSection() {
  const { t } = useI18n()
  const { toast } = useToast()
  const session = getSession()
  const { data: me } = useMe()
  const saveAvatar = useSaveAvatar()
  const removeAvatar = useRemoveAvatar()
  const fileRef = useRef<HTMLInputElement>(null)
  const avatar = me?.avatar ?? null

  function onFileChange(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    e.target.value = '' // permette di selezionare di nuovo lo stesso file
    if (!file) return
    if (!AVATAR_TYPES.includes(file.type) || file.size > MAX_AVATAR_BYTES) {
      toast(t('profile.avatarInvalidTitle'), t('profile.avatarInvalidMsg'), 'error')
      return
    }
    const reader = new FileReader()
    reader.onload = () => {
      saveAvatar.mutate(reader.result as string, {
        onSuccess: () => toast(t('profile.avatarSavedToast'), t('profile.avatarSavedMsg')),
        onError: e => {
          const err = e as ApiError
          toast(t('common.error'), err?.message ?? t('common.unexpected'), 'error')
        }
      })
    }
    reader.readAsDataURL(file)
  }

  function onRemove() {
    removeAvatar.mutate(undefined, {
      onSuccess: () => toast(t('profile.avatarRemovedToast'), t('profile.avatarRemovedMsg')),
      onError: e => {
        const err = e as ApiError
        toast(t('common.error'), err?.message ?? t('common.unexpected'), 'error')
      }
    })
  }

  return (
    <div className="flex items-center gap-4">
      <Avatar src={avatar} name={session?.username} className="h-14 w-14 shrink-0 text-lg" />
      <div className="min-w-0">
        <div className="flex flex-wrap gap-2">
          <Button
            variant="ghost"
            size="sm"
            onClick={() => fileRef.current?.click()}
            disabled={saveAvatar.isPending}
            aria-label={t('profile.avatarChange')}
          >
            {t('profile.avatarChange')}
          </Button>
          {avatar && (
            <Button variant="ghost" size="sm" onClick={onRemove} disabled={removeAvatar.isPending}>
              {t('profile.avatarRemove')}
            </Button>
          )}
        </div>
        <p className="mt-1.5 text-[11.5px] text-faint">{t('profile.avatarHint')}</p>
      </div>
      <input
        ref={fileRef}
        type="file"
        accept={AVATAR_TYPES.join(',')}
        className="hidden"
        onChange={onFileChange}
        aria-hidden
      />
    </div>
  )
}

/** Form di cambio password: 401 (vecchia password errata) → toast con il messaggio API. */
function ChangePasswordForm() {
  const { t } = useI18n()
  const { toast } = useToast()
  const mutation = useChangePassword()

  const [oldPassword, setOldPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirm, setConfirm] = useState('')

  function submit() {
    const old = oldPassword.trim()
    const neu = newPassword.trim()
    const conf = confirm.trim()
    if (!old || !neu || !conf) {
      toast(t('profile.missingTitle'), t('profile.missingMsg'), 'error')
      return
    }
    if (neu !== conf) {
      toast(t('profile.mismatchTitle'), t('profile.mismatchMsg'), 'error')
      return
    }
    mutation.mutate({ oldPassword: old, newPassword: neu }, {
      onSuccess: () => {
        setOldPassword('')
        setNewPassword('')
        setConfirm('')
        toast(t('profile.savedToast'), t('profile.savedMsg'))
      },
      onError: e => {
        const err = e as ApiError
        if (err?.status === 401 || err?.status === 400) {
          toast(t('common.error'), err.message, 'error')
        } else {
          toast(t('common.error'), e instanceof Error ? e.message : t('common.unexpected'), 'error')
        }
      }
    })
  }

  return (
    <div className="rounded-card border border-line bg-card p-5 shadow-card">
      <h2 className="text-[15px] font-bold">{t('profile.changePassword')}</h2>
      <p className="mb-4 mt-1 text-[12px] text-muted">{t('profile.changePasswordHint')}</p>
      <Field label={t('profile.oldPassword')} required>
        <Input
          type="password"
          value={oldPassword}
          onChange={e => setOldPassword(e.target.value)}
          aria-label={t('profile.oldPassword')}
        />
      </Field>
      <Field label={t('profile.newPassword')} required>
        <Input
          type="password"
          value={newPassword}
          onChange={e => setNewPassword(e.target.value)}
          aria-label={t('profile.newPassword')}
        />
      </Field>
      <Field label={t('profile.confirmPassword')} required>
        <Input
          type="password"
          value={confirm}
          onChange={e => setConfirm(e.target.value)}
          aria-label={t('profile.confirmPassword')}
        />
      </Field>
      <Button disabled={mutation.isPending} onClick={submit}>
        {t('profile.save')}
      </Button>
    </div>
  )
}
