import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useI18n } from '../i18n'
import { useToast } from '../lib/toast'
import { ApiError } from '../lib/api'
import { useAdvanced } from '../hooks/use-settings'
import { useActiveMembers } from '../hooks/use-members'
import { useTemplates, useNotificationMutations, type PreviewResp, type SendResp } from '../hooks/use-notifications'
import { Badge } from '../components/ui/badge'
import { Button } from '../components/ui/button'
import { Input } from '../components/ui/input'
import { Select } from '../components/ui/select'
import { Textarea } from '../components/ui/textarea'
import { Dialog, DialogBody, DialogFoot, DialogHead, Field } from '../components/ui/dialog'
import { Table, TBody, Td, THead, Th, Tr } from '../components/ui/table'
import { IconMail } from '../components/icons'

/**
 * NS3 (TNS3.1 + TNS3.2): pagina Notifiche email — client email manuale
 * riservato agli Administrator (guard di ruolo in `App.tsx`).
 *
 * Sezioni:
 * 1. Stato del servizio email (SMTP) + email di prova (`POST /api/admin/notifications/test`);
 * 2. Editor dei template (`GET/PUT /api/notifications/templates`) con segnaposto;
 * 3. Destinatari (OVERDUE o iscritti specifici) + anteprima (`POST /api/notifications/preview`)
 *    + invio (`POST /api/notifications/send`) con riepilogo dei risultati per iscritto.
 */
export function NotificationsPage() {
  const { t } = useI18n()
  const { toast } = useToast()
  const navigate = useNavigate()

  const advanced = useAdvanced()
  const templates = useTemplates()
  const members = useActiveMembers()
  const { saveTemplate, preview, send, testMail } = useNotificationMutations()

  // --- Stato editor template -------------------------------------------------
  const [templateId, setTemplateId] = useState('overdue')
  const [subject, setSubject] = useState('')
  const [body, setBody] = useState('')
  const [dirty, setDirty] = useState(false)

  // --- Stato destinatari / anteprima / invio ---------------------------------
  const [recipientKind, setRecipientKind] = useState<'OVERDUE' | 'MEMBERS'>('OVERDUE')
  const [selectedIds, setSelectedIds] = useState<Set<number>>(new Set())
  const [previewMemberId, setPreviewMemberId] = useState<number | ''>('')
  const [previewOpen, setPreviewOpen] = useState(false)
  const [previewData, setPreviewData] = useState<PreviewResp | null>(null)
  const [confirmOpen, setConfirmOpen] = useState(false)
  const [result, setResult] = useState<SendResp | null>(null)

  const memberList = useMemo(() => members.data?.content ?? [], [members.data])
  const template = templates.data?.find(x => x.id === templateId)

  // Al primo caricamento dei template: carica il primo (default `overdue`)
  // nell'editor senza sovrascrivere le modifiche dell'utente.
  useEffect(() => {
    if (!templates.data || dirty) return
    const first = templates.data.find(x => x.id === templateId) ?? templates.data[0]
    if (!first) return
    setTemplateId(first.id ?? 'overdue')
    setSubject(first.subject ?? '')
    setBody(first.body ?? '')
  }, [templates.data, templateId, dirty])

  function onTemplateChange(id: string) {
    setTemplateId(id)
    const next = templates.data?.find(x => x.id === id)
    if (next) {
      setSubject(next.subject ?? '')
      setBody(next.body ?? '')
    }
    setDirty(false)
  }

  function onMemberToggle(id: number) {
    setSelectedIds(prev => {
      const next = new Set(prev)
      if (next.has(id)) next.delete(id)
      else next.add(id)
      return next
    })
  }

  // --- SMTP: stato + email di prova ------------------------------------------
  const smtpConfigured = Boolean(advanced.data?.smtpHost && advanced.data?.smtpFrom)
  const smtpSummary = advanced.data?.smtpHost
    ? `${advanced.data.smtpHost}:${advanced.data.smtpPort ?? 587} · ${advanced.data.smtpFrom ?? '—'}`
    : ''

  const [testTo, setTestTo] = useState('')
  function sendTest() {
    const to = testTo.trim()
    if (!to) {
      toast(t('notifications.testToMissing'), t('notifications.testToMissingMsg'), 'error')
      return
    }
    testMail.mutate(to, {
      onSuccess: () => {
        setTestTo('')
        toast(t('notifications.testSent'), t('notifications.testSentMsg', { to }))
      },
      onError: e => toast(t('notifications.testFailed'), e instanceof ApiError ? e.message : errMsg(e, t('common.unexpected')), 'error')
    })
  }

  // --- Salvataggio template ---------------------------------------------------
  function saveCurrentTemplate() {
    saveTemplate.mutate(
      { id: templateId, template: { subject: subject.trim(), body } },
      {
        onSuccess: () => {
          setDirty(false)
          toast(t('notifications.template.saved'), t('notifications.template.savedMsg', { name: templateName() }))
        },
        onError: e => toast(t('common.error'), e instanceof ApiError ? e.message : errMsg(e, t('common.unexpected')), 'error')
      }
    )
  }

  function templateName() {
    return templateId === 'overdue' ? t('notifications.template.overdue') : templateId === 'generic' ? t('notifications.template.generic') : templateId
  }

  // --- Anteprima (rende il template SALVATO per un iscritto) ------------------
  function openPreview() {
    if (previewMemberId === '') {
      toast(t('notifications.previewMemberMissing'), t('notifications.previewMemberMissingMsg'), 'error')
      return
    }
    setPreviewData(null)
    setPreviewOpen(true)
    preview.mutate(
      { templateId, memberId: previewMemberId },
      {
        onSuccess: data => setPreviewData(data),
        onError: e => {
          setPreviewOpen(false)
          toast(t('common.error'), e instanceof ApiError ? e.message : errMsg(e, t('common.unexpected')), 'error')
        }
      }
    )
  }

  // --- Invio (conferma → riepilogo risultati) ----------------------------------
  function openSend() {
    if (recipientKind === 'MEMBERS' && selectedIds.size === 0) {
      toast(t('notifications.recipientsEmpty'), t('notifications.recipientsEmptyMsg'), 'error')
      return
    }
    setResult(null)
    setConfirmOpen(true)
  }

  function doSend() {
    setConfirmOpen(false)
    send.mutate(
      {
        templateId,
        recipients:
          recipientKind === 'OVERDUE'
            ? { kind: 'OVERDUE' }
            : { kind: 'MEMBERS', memberIds: [...selectedIds] },
        // override: invia esattamente ciò che l'utente vede nell'editor
        subject: subject.trim(),
        body
      },
      {
        onSuccess: data => {
          setResult(data)
          toast(t('notifications.send.done'), t('notifications.send.doneMsg', {
            sent: data.sent ?? 0,
            failed: data.failed ?? 0,
            skipped: data.skipped ?? 0
          }))
        },
        onError: e => toast(t('common.error'), e instanceof ApiError ? e.message : errMsg(e, t('common.unexpected')), 'error')
      }
    )
  }

  const placeholders =
    templateId === 'overdue'
      ? '{{firstName}} {{lastName}} {{email}} {{appName}} {{appTagline}} {{date}} {{loanCount}} {{overdueBooks}}'
      : '{{firstName}} {{lastName}} {{email}} {{appName}} {{appTagline}} {{date}}'

  return (
    <div className="h-full overflow-y-auto rounded-card border border-line bg-card shadow-card">
      {/* Intestazione */}
      <header className="flex items-center gap-2.5 border-b border-line px-5 py-4">
        <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-primary/10 text-primary">
          <IconMail className="h-4 w-4" />
        </span>
        <h2 className="text-[15px] font-semibold">{t('notifications.title')}</h2>
      </header>

      <div className="space-y-5 px-5 py-5">
        {/* Sezione 1: stato servizio email (SMTP) + email di prova */}
        <section className="rounded-xl border border-line bg-background px-4 py-4">
          <div className="flex flex-wrap items-center gap-2">
            <h3 className="text-[13px] font-semibold">{t('notifications.smtp.title')}</h3>
            {advanced.isLoading ? (
              <Badge variant="slate">{t('common.loading')}</Badge>
            ) : smtpConfigured ? (
              <Badge variant="green">{t('notifications.smtp.configured')}</Badge>
            ) : (
              <Badge variant="amber">{t('notifications.smtp.notConfigured')}</Badge>
            )}
          </div>
          {smtpConfigured ? (
            <p className="mt-1.5 text-[12.5px] text-muted">{smtpSummary}</p>
          ) : (
            <p className="mt-1.5 text-[12.5px] text-muted">{t('notifications.smtp.notConfiguredMsg')}</p>
          )}
          <div className="mt-3 flex flex-wrap items-end gap-2">
            <div className="min-w-[220px] flex-1">
              <Input
                value={testTo}
                onChange={e => setTestTo(e.target.value)}
                placeholder={t('notifications.testToPh')}
                aria-label={t('notifications.testTo')}
              />
            </div>
            <Button variant="outline" size="sm" disabled={testMail.isPending} onClick={sendTest}>
              {t('notifications.testSend')}
            </Button>
          </div>
        </section>

        {/* Sezione 2: editor dei template */}
        <section className="rounded-xl border border-line bg-background px-4 py-4">
          <h3 className="text-[13px] font-semibold">{t('notifications.template.title')}</h3>
          <div className="mt-3">
            <Field label={t('notifications.template.select')}>
              <Select value={templateId} onChange={e => onTemplateChange(e.target.value)} aria-label={t('notifications.template.select')}>
                {(templates.data ?? []).map(x => (
                  <option key={x.id} value={x.id}>
                    {x.id === 'overdue' ? t('notifications.template.overdue') : x.id === 'generic' ? t('notifications.template.generic') : x.id}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label={t('notifications.template.subject')}>
              <Input
                value={subject}
                onChange={e => { setSubject(e.target.value); setDirty(true) }}
                aria-label={t('notifications.template.subject')}
              />
            </Field>
            <Field label={t('notifications.template.body')} hint={t('notifications.template.placeholders', { placeholders })}>
              <Textarea
                rows={8}
                value={body}
                onChange={e => { setBody(e.target.value); setDirty(true) }}
                aria-label={t('notifications.template.body')}
              />
            </Field>
            <div className="flex items-center gap-2">
              <Button size="sm" disabled={saveTemplate.isPending} onClick={saveCurrentTemplate}>
                {t('notifications.template.save')}
              </Button>
              {dirty && <span className="text-[12px] text-muted">{t('notifications.template.unsaved')}</span>}
            </div>
          </div>
        </section>

        {/* Sezione 3: destinatari + anteprima + invio */}
        <section className="rounded-xl border border-line bg-background px-4 py-4">
          <h3 className="text-[13px] font-semibold">{t('notifications.recipients.title')}</h3>
          <div className="mt-3 flex flex-wrap gap-1.5">
            <Button
              variant={recipientKind === 'OVERDUE' ? 'primary' : 'outline'}
              size="sm"
              onClick={() => setRecipientKind('OVERDUE')}
              aria-pressed={recipientKind === 'OVERDUE'}
            >
              {t('notifications.recipients.overdue')}
            </Button>
            <Button
              variant={recipientKind === 'MEMBERS' ? 'primary' : 'outline'}
              size="sm"
              onClick={() => setRecipientKind('MEMBERS')}
              aria-pressed={recipientKind === 'MEMBERS'}
            >
              {t('notifications.recipients.members')}
            </Button>
          </div>

          {recipientKind === 'MEMBERS' && (
            <div className="mt-3">
              {members.isLoading ? (
                <p className="text-[12.5px] text-muted">{t('common.loading')}</p>
              ) : memberList.length === 0 ? (
                <p className="text-[12.5px] text-muted">{t('notifications.recipients.empty')}</p>
              ) : (
                <div className="max-h-[220px] space-y-1 overflow-y-auto rounded-lg border border-line bg-card p-2">
                  {memberList.map(m => {
                    const id = m.id ?? 0
                    const checked = selectedIds.has(id)
                    return (
                      <label key={id} className="flex cursor-pointer items-center gap-2 rounded-md px-2 py-1.5 hover:bg-hover">
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={() => onMemberToggle(id)}
                          className="h-3.5 w-3.5 accent-[var(--color-primary)]"
                        />
                        <span className="flex-1 truncate text-[12.5px]">
                          {m.firstName} {m.lastName}
                        </span>
                        {m.email ? (
                          <span className="truncate text-[12px] text-muted">{m.email}</span>
                        ) : (
                          <Badge variant="slate">{t('notifications.recipients.noEmail')}</Badge>
                        )}
                      </label>
                    )
                  })}
                </div>
              )}
            </div>
          )}

          {/* Anteprima: rende il template salvato per un iscritto di prova */}
          <div className="mt-4 flex flex-wrap items-end gap-2">
            <div className="min-w-[220px] flex-1">
              <Select
                value={String(previewMemberId)}
                onChange={e => setPreviewMemberId(e.target.value === '' ? '' : Number(e.target.value))}
                aria-label={t('notifications.preview.member')}
              >
                <option value="">{t('notifications.preview.member')}</option>
                {memberList.map(m => (
                  <option key={m.id} value={m.id}>
                    {m.firstName} {m.lastName}
                  </option>
                ))}
              </Select>
            </div>
            <Button variant="outline" size="sm" disabled={preview.isPending} onClick={openPreview}>
              {t('notifications.preview.button')}
            </Button>
          </div>
          <p className="mt-1.5 text-[12px] text-muted">{t('notifications.preview.hint')}</p>

          <div className="mt-4">
            <Button disabled={send.isPending} onClick={openSend}>
              {t('notifications.send.button')}
            </Button>
          </div>
        </section>

        {/* Sezione 4: riepilogo dei risultati dell'invio */}
        {result && (
          <section className="rounded-xl border border-line bg-background px-4 py-4">
            <div className="flex flex-wrap items-center gap-2">
              <h3 className="text-[13px] font-semibold">{t('notifications.send.resultTitle')}</h3>
              <Badge variant="green">{t('notifications.send.sent')}: {result.sent ?? 0}</Badge>
              <Badge variant="red">{t('notifications.send.failed')}: {result.failed ?? 0}</Badge>
              <Badge variant="amber">{t('notifications.send.skipped')}: {result.skipped ?? 0}</Badge>
            </div>
            <div className="mt-3 overflow-x-auto">
              <Table>
                <THead>
                  <Tr>
                    <Th>{t('notifications.send.thMember')}</Th>
                    <Th>{t('notifications.send.thEmail')}</Th>
                    <Th>{t('notifications.send.thStatus')}</Th>
                    <Th>{t('notifications.send.thError')}</Th>
                  </Tr>
                </THead>
                <TBody>
                  {(result.details ?? []).map(d => {
                    const m = memberList.find(x => x.id === d.memberId)
                    return (
                      <Tr key={d.memberId ?? d.email}>
                        <Td>{m ? `${m.firstName} ${m.lastName}` : d.memberId ?? '—'}</Td>
                        <Td>{d.email ?? '—'}</Td>
                        <Td>
                          {d.status === 'SENT' ? (
                            <Badge variant="green">{t('notifications.send.statusSent')}</Badge>
                          ) : d.status === 'FAILED' ? (
                            <Badge variant="red">{t('notifications.send.statusFailed')}</Badge>
                          ) : (
                            <Badge variant="amber">{t('notifications.send.statusNoEmail')}</Badge>
                          )}
                        </Td>
                        <Td>{d.error ?? '—'}</Td>
                      </Tr>
                    )
                  })}
                </TBody>
              </Table>
            </div>
          </section>
        )}
      </div>

      {/* Dialog: anteprima del template per un iscritto */}
      <Dialog open={previewOpen} onClose={() => setPreviewOpen(false)}>
        <DialogHead title={t('notifications.preview.title')} onClose={() => setPreviewOpen(false)} />
        <DialogBody>
          {preview.isPending && !previewData ? (
            <p className="text-[13px] text-muted">{t('common.loading')}</p>
          ) : previewData ? (
            <div className="space-y-3">
              <Field label={t('notifications.preview.subject')}>
                <p className="rounded-md bg-muted px-2.5 py-1.5 text-[13px]">{previewData.subject ?? '—'}</p>
              </Field>
              <Field label={t('notifications.preview.body')}>
                <pre className="max-h-[280px] overflow-y-auto whitespace-pre-wrap rounded-md bg-muted px-2.5 py-2 text-[13px]">
                  {previewData.body ?? '—'}
                </pre>
              </Field>
            </div>
          ) : (
            <p className="text-[13px] text-muted">—</p>
          )}
        </DialogBody>
        <DialogFoot>
          <Button variant="outline" size="sm" onClick={() => setPreviewOpen(false)}>
            {t('common.close')}
          </Button>
        </DialogFoot>
      </Dialog>

      {/* Dialog: conferma dell'invio */}
      <Dialog open={confirmOpen} onClose={() => setConfirmOpen(false)}>
        <DialogHead title={t('notifications.send.confirmTitle')} onClose={() => setConfirmOpen(false)} />
        <DialogBody>
          <p className="text-[13px] text-muted">
            {t('notifications.send.confirmBody', { name: templateName() })}
          </p>
        </DialogBody>
        <DialogFoot>
          <Button variant="outline" size="sm" onClick={() => setConfirmOpen(false)}>
            {t('common.cancel')}
          </Button>
          <Button disabled={send.isPending} onClick={doSend}>
            {t('notifications.send.confirmBtn')}
          </Button>
        </DialogFoot>
      </Dialog>
    </div>
  )
}

/** Messaggio di errore generico (stesso pattern delle altre pagine). */
function errMsg(e: unknown, fallback: string): string {
  return e instanceof Error ? e.message : fallback
}
