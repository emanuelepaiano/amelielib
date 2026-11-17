import { useState } from 'react'
import { ApiError } from '../lib/api'
import { getSession } from '../lib/auth'
import { useToast } from '../lib/toast'
import { useI18n } from '../i18n'
import { useChangePassword } from '../hooks/use-change-password'
import { Badge } from '../components/ui/badge'
import { Button } from '../components/ui/button'
import { Field } from '../components/ui/dialog'
import { Input } from '../components/ui/input'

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
        <dl className="space-y-3 text-[13.5px]">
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
