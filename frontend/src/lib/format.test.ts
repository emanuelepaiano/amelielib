import { describe, expect, it } from 'vitest'
import { addDaysISO, fmtDate, todayISO } from './format'

describe('format', () => {
  it('fmtDate converte ISO in gg/mm/aaaa', () => {
    expect(fmtDate('2026-11-15')).toBe('15/11/2026')
  })

  it('fmtDate gestisce valori nulli', () => {
    expect(fmtDate(null)).toBe('—')
    expect(fmtDate(undefined)).toBe('—')
  })

  it('addDaysISO aggiunge giorni al giorno locale corrente', () => {
    expect(addDaysISO(14) > todayISO()).toBe(true)
    const parts = addDaysISO(0).split('-')
    expect(parts).toHaveLength(3)
  })
})
