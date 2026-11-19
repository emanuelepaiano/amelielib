/**
 * AM10 (TAM10.2): contatore delle righe di dati di un CSV (stesso parsing
 * RFC-4180 del backend: campi tra virgolette possono contenere virgole,
 * virgolette raddoppiate e a capo). Il conteggio salta l'intestazione
 * (prima riga non vuota) e le righe completamente vuote (a capo finale).
 */
export function countCsvRows(text: string): number {
  if (text.startsWith('\uFEFF')) text = text.slice(1) // BOM opzionale (export Excel)
  let inQuotes = false
  let fieldLen = 0
  let commaCount = 0
  let seenHeader = false
  let dataRows = 0

  const finishRow = () => {
    // riga completamente vuota = un solo campo bianco (a capo finale)
    const isBlank = commaCount === 0 && fieldLen === 0
    if (!isBlank) {
      if (!seenHeader) {
        seenHeader = true // la prima riga non vuota è l'intestazione
      } else {
        dataRows++
      }
    }
    fieldLen = 0
    commaCount = 0
  }

  for (let i = 0; i < text.length; i++) {
    const c = text[i]
    if (inQuotes) {
      if (c === '"') {
        if (i + 1 < text.length && text[i + 1] === '"') {
          i++
          fieldLen++
        } else {
          inQuotes = false
        }
      } else {
        fieldLen++
      }
    } else if (c === '"' && fieldLen === 0) {
      inQuotes = true
    } else if (c === ',') {
      commaCount++
      fieldLen = 0
    } else if (c === '\n' || c === '\r') {
      if (c === '\r' && i + 1 < text.length && text[i + 1] === '\n') i++
      finishRow()
    } else {
      fieldLen++
    }
  }
  if (fieldLen > 0 || commaCount > 0) finishRow()
  return dataRows
}
