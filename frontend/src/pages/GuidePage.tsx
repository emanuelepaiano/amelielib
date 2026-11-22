import { useI18n } from '../i18n'

/**
 * UX2: pagina **Guida** — mostra la documentazione del progetto (HTML statico
 * in `frontend/public/docs`, servito da `/docs/index.html` dallo stesso
 * jar/container in produzione e dal dev server Vite in sviluppo) dentro un
 * browser interno (iframe, same origin). La voce di accesso è nella topbar
 * (menu utente) e nella zona utente della sidebar, vicino a Profilo e
 * Impostazioni.
 */
export function GuidePage() {
  const { t } = useI18n()

  return (
    <div className="h-full overflow-hidden rounded-card border border-line bg-card shadow-card">
      <iframe
        src="/docs/index.html"
        title={t('nav.guide')}
        className="h-full w-full border-0 bg-card"
      />
    </div>
  )
}
