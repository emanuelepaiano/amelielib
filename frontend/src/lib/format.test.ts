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

  it('fmtDate usa la locale della lingua UI (FE10: en-GB day-first)', () => {
    expect(fmtDate('2026-11-15', 'en')).toBe('15/11/2026')
    expect(fmtDate('2026-11-15', 'it')).toBe('15/11/2026')
  })

  it('FE11/FE12: fmtDate usa la locale di ogni lingua (fr/es gg/mm/aaaa, de/ru dotati, zh/ja/fa aaaa/mm/gg, ar numerazione latina)', () => {
    // ar può includere U+200F (marca RTL) dopo i numeri: si normalizza per l'assert
    const norm = (s: string) => s.replace(/\u200f/g, '')
    expect(fmtDate('2026-11-15', 'fr')).toBe('15/11/2026')
    expect(fmtDate('2026-11-15', 'es')).toBe('15/11/2026')
    expect(fmtDate('2026-11-15', 'de')).toBe('15.11.2026')
    expect(fmtDate('2026-11-15', 'ru')).toBe('15.11.2026')
    expect(fmtDate('2026-11-15', 'zh')).toBe('2026/11/15')
    expect(fmtDate('2026-11-15', 'ja')).toBe('2026/11/15')
    expect(norm(fmtDate('2026-11-15', 'ar'))).toBe('15/11/2026')
    // fa: calendario gregoriano (il default è jalali) + numerazione latina, ordine aaaa/mm/gg
    expect(fmtDate('2026-11-15', 'fa')).toBe('2026/11/15')
  })

  it('addDaysISO aggiunge giorni al giorno locale corrente', () => {
    expect(addDaysISO(14) > todayISO()).toBe(true)
    const parts = addDaysISO(0).split('-')
    expect(parts).toHaveLength(3)
  })
})
