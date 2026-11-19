import { describe, expect, it } from 'vitest'
import { countCsvRows } from './csv'

describe('countCsvRows', () => {
  it('conta le righe di dati saltando l\'intestazione', () => {
    expect(countCsvRows('title,author\nA,B\nC,D\n')).toBe(2)
  })

  it('gestisce BOM e terminazioni CRLF', () => {
    expect(countCsvRows('\uFEFFtitle,author\r\nA,B\r\n')).toBe(1)
  })

  it('ignora la riga vuota finale', () => {
    expect(countCsvRows('title,author\nA,B\n\n')).toBe(1)
  })

  it('conta i campi con a capo tra virgolette come una sola riga', () => {
    expect(countCsvRows('title,author,desc\nA,B,"x\ny"\n')).toBe(1)
  })

  it('file vuoto o solo intestazione → 0', () => {
    expect(countCsvRows('')).toBe(0)
    expect(countCsvRows('title,author\n')).toBe(0)
  })
})
