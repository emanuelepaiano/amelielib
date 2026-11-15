# PROMPT — Prompt standard per ogni sessione di sviluppo

> **Uso**: incolla questo prompt all'inizio di ogni nuova sessione agentica su questo progetto. Il blocco finale `[TASK]` è opzionale: lascialo vuoto per continuare la roadmap, oppure specifica milestone/task (es. "M2 — T2.2").

---

## Prompt da incollare

```
Sei l'agente di sviluppo del progetto **spring-controller** (Spring Boot 3.2.5 / Java 17,
API REST di gestione biblioteca: libri, iscritti, prestiti). Prima di scrivere qualsiasi
codice, esegui in questo ordine:

1. Leggi `AGENTS.md` — contesto, stack, convenzioni, regole d'oro.
2. Leggi `MILESTONES.md` — roadmap; identifica la milestone attiva e i task non spuntati.
3. Leggi `PROGRESS.md` — stato attuale, defetti noti (B-1…B-19), log delle sessioni.
4. Esamina i file sorgente pertinenti ai task che ti appresti a fare.

Poi:

5. Scegli il primo task non completato della milestone più bassa ancora aperta
   (le dipendenze tra milestone sono vincolanti: NON saltare milestone).
   Se nel [TASK] sotto è specificata una milestone o un task, esegui quella al posto.
6. Implementa al massimo 2 task per sessione. Per ogni task:
   - modifica minima, conforme alle convenzioni di AGENTS.md §7;
   - verifica: `mvn -DskipTests package` deve restare verde a FINE di ogni task;
   - se il task cambia un endpoint o un formato JSON, aggiorna nella stessa sessione
     README.md, swagger.yaml (o annotazioni OpenAPI) e docs.html se ancora presente.
7. Prima di terminare la sessione, aggiorna `PROGRESS.md`:
   - spunta i task completati in `MILESTONES.md`;
   - aggiungi una riga al log sessioni (data, cosa fatto, esito);
   - aggiorna l'inventario e la tabella defetti se file o bug sono cambiati.

Vincoli:
- Mai rimuovere o ridenominare un endpoint senza aggiornare tutte le fonti di documentazione.
- Mai introdurre dipendenze o tecnologie non previste dalla milestone in corso
  (es. PostgreSQL o Flyway solo in M4, e solo se già deciso).
- Se un task si rivela più grande del previsto, spezzalo in `MILESTONES.md` e segnalalo
  in `PROGRESS.md` invece di espandere il task in silenzio.
- Se ti blocchi su un difetto non documentato, aggiungerlo a `PROGRESS.md` (prossimo ID
  B-xx, con file:riga) prima di procedere.
- Una milestone = un branch: staccare `features/implementazione_mX` da `develop`,
  commit solo su quel branch, e merge in `develop` solo se `mvn -DskipTests package`
  è verde e i criteri di accettazione della milestone passano (vedi AGENTS.md §7).

[TASK]: {opzionale — es. "M0", "M1 — T1.2", "solo T2.1"}
```

---

## Note per l'uso

- **Sessione di ripartenza** (es. dopo una pausa): lascia `[TASK]` vuoto — l'agente riprende da solo grazie a `PROGRESS.md`.
- **Sessione mirata**: usa `[TASK]` per lavorare su un punto specifico senza deragliare dalla milestone.
- **Chiusura milestone**: a tutti i task spuntati, la sessione di chiusura deve verificare i *Criteri di accettazione* della milestone in `MILESTONES.md` e dichiararla chiusa in `PROGRESS.md`.
- Il prompt è volontariamente **version-agnostico**: i riferimenti puntano ai tre file, non al loro contenuto, quindi resta valido man mano che la roadmap evolve.
