# Napkin Runbook

## Curation Rules
- Re-prioritize on every read.
- Keep recurring, high-value notes only.
- Max 10 items per category.
- Each item includes date + "Do instead".

## Execution & Validation (Highest Priority)
1. **[2026-12-06] Backend serves pre-built `frontend/dist` on `PORT`**
   Do instead: After editing `frontend/`, run `npm run build:frontend` so `backend/src/server.ts` serves the updated UI.
2. **[2026-12-06] Windows sandbox blocks `.git/*.lock`, npm symlinks, and external network**
   Do instead: Run `git` write/network commands, `npm install`, and user-facing dev servers with `BypassSandbox: true`.

## Domain Behavior Guardrails
1. **[2026-12-06] Variable packaging and supplier lot priority**
   Do instead: Never hardcode box size (`contenance_unitaire` is editable per `PaletteLigne`); always prioritize supplier lot (`INT-FOURN-DATE-BON` fallback only when absent).
2. **[2026-12-06] Atelier routing Poka-Yoke**
   Do instead: Validate `Article.atelier_autorise == OF.atelier` before allowing any `Sortie` from Magasin.

## User Directives
1. **[2026-12-06] Ponytail simplicity + leave `.agents/skills/` uncommitted until final push**
   Do instead: Keep changes minimal and direct (YAGNI); do not `git push` `.agents/skills/` until the user asks at the end.
