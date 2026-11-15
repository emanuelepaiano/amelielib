#!/usr/bin/env node
// Rigenera src/client/types.ts dalla spec OpenAPI live dell'API v1.0.0
// (springdoc, GET /v3/api-docs). Uso: backend avviato, poi `npm run gen:types`.
// L'URL è overridibile con l'env VITE_API_BASE (default http://localhost:8080).
import { writeFile } from 'node:fs/promises'
import { execFileSync } from 'node:child_process'
import path from 'node:path'

const base = process.env.VITE_API_BASE ?? 'http://localhost:8080'
const specUrl = `${base}/v3/api-docs`
const out = path.join(import.meta.dirname, '..', 'src', 'client', 'types.ts')

const res = await fetch(specUrl)
if (!res.ok) {
  console.error(`Errore: impossibile scaricare ${specUrl} (HTTP ${res.status}). Avvia il backend.`)
  process.exit(1)
}
const spec = await res.json()

const specFile = path.join(import.meta.dirname, '..', '.openapi.json')
await writeFile(specFile, JSON.stringify(spec, null, 2))
execFileSync(path.join(import.meta.dirname, '..', 'node_modules', '.bin', 'openapi-typescript'), [
  specFile,
  '-o',
  out
])
console.log(`Tipi rigenerati da ${specUrl} → src/client/types.ts`)
