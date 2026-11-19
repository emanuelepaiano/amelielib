import { useRef, useState, type ChangeEvent } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { ApiError, api, apiText } from '../lib/api'
import { useToast } from '../lib/toast'
import { useI18n } from '../i18n'
import { countCsvRows } from '../lib/csv'
import { downloadText } from '../lib/download'
import { Button } from './ui/button'
import { Dialog, DialogBody, DialogFoot, DialogHead } from './ui/dialog'
import { IconDownload, IconUpload } from './icons'

export type CsvTable = 'books' | 'members' | 'loans'

/**
 * AM10 (TAM10.2): toolbar di export/import CSV per le tabelle.
 * - **Esporta CSV**: download client-side del file da `GET /api/export/<tabella>`
 *   (tutte le righe, CSV UTF-8 con BOM).
 * - **Importa CSV** (opzionale): file CSV + dialog di conferma con il
 *   conteggio delle righe → `POST /api/import/<tabella>` (multipart);
 *   l'import è atomico lato API (una riga invalida → 400, nessun dato).
 * Tutte le stringhe per l'utente dai dizionari i18n (it/en).
 */
export function CsvToolbar({ table, importable = false }: { table: CsvTable; importable?: boolean }) {
  const { t } = useI18n()
  const { toast } = useToast()
  const qc = useQueryClient()
  const fileRef = useRef<HTMLInputElement>(null)
  const [exporting, setExporting] = useState(false)
  const [pending, setPending] = useState<{ name: string; text: string; rows: number } | null>(null)
  const [importing, setImporting] = useState(false)

  const onExport = async () => {
    setExporting(true)
    try {
      const text = await apiText(`/api/export/${table}`)
      const stamp = new Date().toISOString().slice(0, 10)
      downloadText(`${table}-${stamp}.csv`, text, 'text/csv;charset=UTF-8')
      toast(t('csv.exportToast'), t('csv.exportMsg'))
    } catch (e) {
      toast(t('common.error'), errMsg(e, t('common.unexpected')), 'error')
    } finally {
      setExporting(false)
    }
  }

  const onFile = (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    e.target.value = '' // permetti la stessa selezione di nuovo
    if (!file) return
    // FileReader (readAsText): compatto con l'ambiente di test jsdom
    const reader = new FileReader()
    reader.onload = () => {
      const text = typeof reader.result === 'string' ? reader.result : ''
      const rows = countCsvRows(text)
      if (rows === 0) {
        toast(t('csv.emptyTitle'), t('csv.emptyMsg'), 'error')
        return
      }
      setPending({ name: file.name, text, rows })
    }
    reader.onerror = () => toast(t('common.error'), t('common.unexpected'), 'error')
    reader.readAsText(file)
  }

  const confirmImport = async () => {
    const p = pending
    if (!p) return
    setImporting(true)
    try {
      const fd = new FormData()
      fd.append('file', new Blob([p.text], { type: 'text/csv' }), p.name)
      const res = await api<{ imported: number }>(`/api/import/${table}`, { method: 'POST', body: fd })
      // l'import aggiunge righe: invalida la cache della tabella
      qc.invalidateQueries({ queryKey: [table] })
      toast(t('csv.importToast'), t('csv.importMsg', { rows: res.imported }))
      setPending(null)
    } catch (e) {
      const err = e as ApiError
      toast(t('common.error'), err?.status ? err.message : errMsg(e, t('common.unexpected')), 'error')
    } finally {
      setImporting(false)
    }
  }

  return (
    <>
      {/* File input nascosto: aperto dal pulsante "Importa CSV" */}
      {importable ? (
        <input
          ref={fileRef}
          type="file"
          accept=".csv,text/csv"
          className="hidden"
          aria-hidden="true"
          tabIndex={-1}
          onChange={onFile}
        />
      ) : null}
      {importable ? (
        <Button
          variant="outline"
          onClick={() => fileRef.current?.click()}
        >
          <IconUpload size={14} /> {t('csv.import')}
        </Button>
      ) : null}
      <Button
        variant="outline"
        disabled={exporting}
        onClick={() => void onExport()}
      >
        <IconDownload size={14} /> {exporting ? t('csv.exporting') : t('csv.export')}
      </Button>

      {/* Conferma import (conteggio righe + avvertenza atomicità) */}
      <Dialog open={pending !== null} onClose={() => !importing && setPending(null)}>
        <DialogHead title={t('csv.importDialog')} onClose={() => !importing && setPending(null)} />
        <DialogBody>
          <p className="text-[13.5px]">{t('csv.importBody', { file: pending?.name ?? '', rows: pending?.rows ?? 0 })}</p>
        </DialogBody>
        <DialogFoot>
          <Button variant="outline" disabled={importing} onClick={() => setPending(null)}>
            {t('common.cancel')}
          </Button>
          <Button disabled={importing} onClick={() => void confirmImport()}>
            {importing ? t('csv.importing') : t('csv.importConfirm')}
          </Button>
        </DialogFoot>
      </Dialog>
    </>
  )
}

function errMsg(e: unknown, fallback: string): string {
  return e instanceof Error ? e.message : fallback
}
