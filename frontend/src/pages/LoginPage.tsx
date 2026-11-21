import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { useI18n } from '../i18n'
import { Button } from '../components/ui/button'
import { Input } from '../components/ui/input'
import { useLogin } from '../hooks/use-auth'
import { useBrand } from '../hooks/use-brand'
import { LanguageSelect } from '../components/language-select'
import { ApiError } from '../lib/api'
import { useToast } from '../lib/toast'

/**
 * FE9: schermata di login.
 * Al successo salva la sessione e porta alla dashboard; credenziali errate →
 * toast con il messaggio dell'API (400/401).
 * FE10: stringhe per l'utente dai dizionari i18n (it/en).
 * AM14: identità dell'app (`GET /api/brand`, pubblico) mostrata anche qui,
 * prima dell'autenticazione: logo personalizzato (o icona di default) e nome
 * configurato in Impostazioni → Avanzate.
 * UX2: nessun suggerimento delle credenziali di default in schermata;
 * selettore di lingua (FE10) presente anche qui e firma dell'autore
 * del progetto (Emanuele Paiano).
 */
export function LoginPage() {
  const { t } = useI18n()
  const { data: brand } = useBrand()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const login = useLogin()
  const navigate = useNavigate()
  const { toast } = useToast()

  const busy = login.isPending

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    if (busy) return
    login.mutate(
      { username: username.trim(), password },
      {
        onSuccess: () => navigate('/', { replace: true }),
        onError: (error: unknown) => {
          if (error instanceof ApiError) {
            toast(t('login.denied'), error.message, 'error')
          } else {
            toast(t('login.denied'), t('login.unexpected'), 'error')
          }
        }
      }
    )
  }

  return (
    <div className="flex h-full items-center justify-center bg-bg p-4">
      <div className="w-full max-w-[380px] rounded-card border border-line bg-card p-6 shadow-card">
        <div className="mb-5 flex flex-col items-center gap-2 text-center">
          {/* AM14: logo personalizzato dall'identità dell'app (o icona di default) */}
          {brand?.logo ? (
            <img
              src={brand.logo}
              alt=""
              className="h-11 w-11 shrink-0 rounded-[10px] object-cover"
            />
          ) : (
            <div className="flex h-11 w-11 items-center justify-center rounded-[10px] bg-primary text-white">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" className="h-5 w-5">
                <path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20" />
                <path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z" />
              </svg>
            </div>
          )}
          <h1 className="text-[18px] font-bold">{brand?.name ?? t('login.title')}</h1>
          <p className="text-[13px] text-muted">{t('login.subtitle')}</p>
        </div>

        <form onSubmit={onSubmit} className="flex flex-col gap-3">
          <label className="flex flex-col gap-1.5 text-[12.5px] font-medium text-muted">
            {t('login.username')}
            <Input
              value={username}
              onChange={e => setUsername(e.target.value)}
              placeholder={t('login.usernamePh')}
              autoComplete="username"
              autoFocus
              disabled={busy}
              required
            />
          </label>
          <label className="flex flex-col gap-1.5 text-[12.5px] font-medium text-muted">
            {t('login.password')}
            <Input
              type="password"
              value={password}
              onChange={e => setPassword(e.target.value)}
              placeholder="••••••••"
              autoComplete="current-password"
              disabled={busy}
              required
            />
          </label>
          <Button type="submit" disabled={busy} className="mt-1 justify-center">
            {busy ? t('login.submitBusy') : t('login.submit')}
          </Button>
        </form>

        {/* UX2: selettore di lingua (FE10) + firma dell'autore del progetto —
            S66: nome come link al sito emanuelepaiano.com */}
        <div className="mt-4 flex items-center justify-between gap-3">
          <p className="min-w-0 truncate text-[12px] text-faint">
            <a
              href="https://emanuelepaiano.com"
              target="_blank"
              rel="noreferrer"
              className="text-primary hover:underline"
            >
              {t('login.author')}
            </a>
          </p>
          <LanguageSelect />
        </div>
      </div>
    </div>
  )
}
