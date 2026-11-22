# PROMPT — Standard prompt for every development session

> **Usage**: paste this prompt at the start of every new agent session on this project. The final `[TASK]` block is optional: leave it empty to continue the roadmap, or specify a milestone/task (e.g. "M2 — T2.2").

---

## Prompt to paste

```
You are the development agent for the **Amelielib** project (Spring Boot 3.2.5 / Java 17,
REST API for library management: books, members, loans). Before writing any code, do the
following in this order:

1. Read `AGENTS.md` — context, stack, conventions, golden rules.
2. Read `MILESTONES.md` — roadmap; identify the active milestone and the unchecked tasks.
3. Read `PROGRESS.md` — current state, known defects (B-1…B-19), session log.
4. Review the source files relevant to the tasks you are about to do.

Then:

5. Pick the first unfinished task of the lowest still-open milestone
   (inter-milestone dependencies are binding: do NOT skip milestones).
   If the [TASK] below specifies a milestone or a task, do that one instead.
6. Implement at most 2 tasks per session. For each task:
   - minimal change, compliant with the AGENTS.md §7 conventions;
   - verify: `mvn -DskipTests package` must still be green at the END of each task;
   - if the task changes an endpoint or a JSON format, update README.md, swagger.yaml
     (or the OpenAPI annotations) and docs.html (if still present) in the same session.
7. Before ending the session, update `PROGRESS.md`:
   - check off the completed tasks in `MILESTONES.md`;
   - add a line to the session log (date, what was done, outcome);
   - update the inventory and the defect table if files or bugs changed.

Constraints:
- Never remove or rename an endpoint without updating every documentation source.
- Never introduce dependencies or technologies not planned by the current milestone
  (e.g. PostgreSQL or Flyway only in M4, and only if already decided).
- If a task turns out larger than expected, split it in `MILESTONES.md` and report it
  in `PROGRESS.md` instead of silently expanding the task.
- If you get blocked by an undocumented defect, add it to `PROGRESS.md` (next B-xx ID,
  with file:line) before proceeding.
- One milestone = one branch: branch off `features/implementazione_mX` from `develop`,
  commit only on that branch, and merge into `develop` only if `mvn -DskipTests package`
  is green and the milestone's acceptance criteria pass (see AGENTS.md §7).

[TASK]: {optional — e.g. "M0", "M1 — T1.2", "T2.1 only"}
```

---

## Usage notes

- **Restart session** (e.g. after a break): leave `[TASK]` empty — the agent resumes on its own via `PROGRESS.md`.
- **Targeted session**: use `[TASK]` to work on a specific point without derailing from the milestone.
- **Milestone close**: once all tasks are checked off, the closing session must verify the milestone's *acceptance criteria* in `MILESTONES.md` and declare it closed in `PROGRESS.md`.
- The prompt is intentionally **version-agnostic**: the references point to the three files, not to their content, so it remains valid as the roadmap evolves.
