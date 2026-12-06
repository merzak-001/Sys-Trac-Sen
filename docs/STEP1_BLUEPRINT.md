# Sys-Trac-Sen — Step 1 Implementation Blueprint

> **Scope of Step 1:** Simple, operator-first traceability from **Supplier Arrival → Contrôle Technique → Magasin QR Verification & SAP Entry → Sortie to Ateliers via OF**, with zero dead ends for Phase 2 (production returns & full genealogy).

---

## 1. Core Floor & Operator Rules (Agreed)
1. **Operator Simplicity:** Android UI uses **Scan → Verify big numbers → Tap `+ / -` or Confirm** (max 2–3 taps, no mental math).
2. **1 QR per Physical Support:** 1 QR sticker per **Pallet** (including mixed raw-material pallets) or per **standalone Caisse**. Never label/scan every inner carton inside a pallet.
3. **Universal QR Format (Supplier + Internal Fallback):**
   - **Single-article support:** `PAL_ID|ARTICLE|LOT|TYPE_EMB|NB_EMB|QTE_PAR_EMB|UNITE`
   - **Mixed-material pallet:** `PAL_ID` on line 1, followed by `ARTICLE|LOT|TYPE_EMB|NB_EMB|QTE_PAR_EMB|UNITE` per material line.
   - **Non-compliant suppliers:** Stick a pre-printed internal `PAL-xxxx` sticker (or print one), scan it, select Article from the Bon, enter Lot + Count.
4. **Supplier Lot Priority:**
   - Always record the **supplier's exact lot number** (`lot_source = 'FOURNISSEUR'`) for supplier recall/reference.
   - Only if the supplier cannot provide one, auto-generate: `INT-<CODE_FOURNISSEUR>-<YYYYMMDD>-<BON>` (`lot_source = 'INTERNE'`).
5. **Flexible Packaging (`contenance` is never locked):**
   - `Articles.contenance_defaut` is only a pre-fill suggestion.
   - Each `PaletteLigne` saves its own actual `contenance_unitaire` (e.g. `72`, `60`, `504`, `25`) and tracks `qte_restante_base` (`pce` / `kg`).
   - Opened cartons automatically display as `X Cartons + Y pce (entamé)`.
6. **Lightweight `OF` (Ordre de Fabrication):**
   - Magasinier creates the `OF` in **SAP**, then enters **`numero_of` + `atelier` + `quantite_of`** in `Sys-Trac-Sen` (no BOMs or injection scheduling yet) to track how much has been launched vs. planned.

---

## 2. Step 1 End-to-End Workflow (Diagram)

```mermaid
flowchart TD
    subgraph INBOUND["1. Réception & Contrôle"]
        A["Appro: Réception SAP + Bon de Réception"] --> QC["Contrôle Technique (Gamme de contrôle)"]
        QC -- "Non-Conforme" --> REB["Quarantaine / Rebut"]
        QC -- "Conforme" --> MAG["Magasinier: Scan QR Palettes + Vérif Qtés"]
        MAG --> SAP_IN["Magasinier: Saisie Résumé vérifié dans SAP"]
    end

    subgraph STOCK["2. Stock Magasin"]
        PAL[("Palettes & PaletteLignes\n(Lot Fournisseur + Emballage + Qté base)")]
    end

    subgraph OUTBOUND["3. Sortie Production via OF"]
        OF["Magasinier crée OF depuis SAP\n(N° OF + Atelier + Qté cible)"]
        SCAN_OUT["3-Tap Sortie Android:\n1. Choisir OF / Atelier\n2. Scanner QR Palette\n3. Palette / Carton-Sac / pce-kg"]
        CHK{"Article autorisé\npour cet Atelier ?"}
        BLK["Blocage Poka-Yoke\n(Mauvais Atelier)"]
        LOG["Déduit Stock + Log MouvementsSortie\n(OF + Lot + Qté + Heure)"]
        AT["Ateliers\n(Injection / Montage / Étalonnage)"]

        OF --> SCAN_OUT
        PAL --> SCAN_OUT
        SCAN_OUT --> CHK
        CHK -- "Non" --> BLK
        CHK -- "Oui" --> LOG
        LOG --> AT
    end

    MAG --> PAL
```

---

## 3. Step 1 Data Model (`SQL Server`)

```mermaid
erDiagram
    ARTICLES {
        int id PK
        string code
        string name
        string unite_base
        string type_emballage_defaut
        decimal contenance_defaut
        string atelier_autorise
    }

    BONS_RECEPTION {
        int id PK
        string numero_reception
        string fournisseur
        string statut
        string decision_technique
        string decision_magasin
    }

    PALETTES {
        int id PK
        string code_palette
        int reception_id FK
        string fournisseur
        string statut
        datetime date_entree
    }

    PALETTE_LIGNES {
        int id PK
        int palette_id FK
        string article_code
        string lot_fournisseur
        string lot_source
        string type_emballage
        decimal contenance_unitaire
        string unite_base
        decimal qte_initiale_base
        decimal qte_restante_base
    }

    ORDRES_FABRICATION {
        int id PK
        string numero_of
        string atelier
        decimal quantite_of
        string unite
        string statut
        datetime date_creation
    }

    MOUVEMENTS_SORTIE {
        int id PK
        int of_id FK
        int palette_id FK
        int palette_ligne_id FK
        string article_code
        string lot_fournisseur
        string atelier_destination
        string mode_sortie
        decimal qte_emballage_sortie
        decimal qte_base_sortie
        string operateur
        datetime date_sortie
    }

    BONS_RECEPTION ||--o{ PALETTES : "reçoit"
    PALETTES ||--|{ PALETTE_LIGNES : "contient"
    ARTICLES ||--o{ PALETTE_LIGNES : "référence"
    ORDRES_FABRICATION ||--o{ MOUVEMENTS_SORTIE : "alimente"
    PALETTE_LIGNES ||--o{ MOUVEMENTS_SORTIE : "déduit"
```

---

## 4. Technical Build Plan (3 Modules)

### A. Database & Backend (`database/` & `backend/src/`)
1. **SQL Migration:**
   - Extend `Articles` (`unite_base`, `type_emballage_defaut`, `contenance_defaut`, `atelier_autorise`).
   - Create `PaletteLignes`, `OrdresFabrication`, and `MouvementsSortie` (keeping `Palettes` as the physical carrier).
2. **QR Parser (`parseQrPayload`):**
   - Support single-line and multi-line `PAL_ID|ARTICLE|LOT|TYPE_EMB|NB_EMB|QTE_PAR_EMB|UNITE` + existing JSON/caisse QRs.
3. **API Endpoints:**
   - `POST /api/receptions/:id/scan-palette` — Save/verify scanned `Palette` + `PaletteLignes` (blocks duplicate `code_palette`, supports editable qty & `INT-...` lot fallback).
   - `GET /api/receptions/:id/sap-summary` — Aggregated verified `pce`/`kg` totals per article + écarts for fast SAP entry.
   - `GET/POST /api/of` — List/create `OrdresFabrication` (`numero_of`, `atelier`, `quantite_of`) + launched totals.
   - `POST /api/sorties` — Validate `atelier_autorise`, deduct `qte_restante_base`, update `Palettes.statut` (`DISPONIBLE` → `PARTIELLE` → `SORTIE`), and log `MouvementsSortie`.

### B. Android App (`android/app/src/main/java/com/sensus/tracabilite/`)
1. **Magasin Reception Scan Screen:**
   - Scan QR → editable verification card (`NB_EMB × QTE_PAR_EMB = Total`) → **Confirmer** + **"Résumé SAP"** tab.
2. **3-Tap Sortie Screen + OF Selector:**
   - Pick/quick-create `OF` (`Atelier` auto-selected) → Scan `PAL-xxx` (or manual search) → Pick `Palette complète` / `Par Carton-Sac-Caisse` / `À l'unité (pce/kg)` → Confirm.

### C. Web UI (`frontend/src/`)
1. **Articles Page:** Add packaging defaults & `atelier_autorise`.
2. **Magasin / Palettes Page:** Expandable multi-line pallet view (showing `X Cartons + Y pce` remaining) + **OF Tracking & Sorties History** tab.

---

## 5. Conditions, Controls & Factors That Affect This Blueprint

### A. Quality & Traceability Conditions (Hard Rules)
1. **QC Gate Before Stock:** No palette can move to `DISPONIBLE` until `Contrôle Technique` validates it (`CONFORME` or `AVEC_RESERVE`). `NON_CONFORME` stays isolated in `BLOQUE_REBUT`.
2. **Supplier Lot Priority:** `lot_fournisseur` must always capture the **supplier's real lot** (`lot_source = 'FOURNISSEUR'`) for supplier defect claims. Internal fallback (`INT-<CODE_FOURNISSEUR>-<YYYYMMDD>-<BON>`, `lot_source = 'INTERNE'`) is **only** used when the supplier cannot provide one.
3. **Immutable Audit Trail:** Every validation, quantity edit, and `OF` sortie records `User + Role + Timestamp + Lot + Qty`.

### B. Packaging & Quantity Conditions
4. **Never Hardcode Box Size:** `Articles.contenance_defaut` (e.g. `72`) is only a pre-fill suggestion. Each `PaletteLigne` saves its own actual `contenance_unitaire` (e.g. `60` or `45` for a partial box) and can be edited on scan.
5. **Base Unit as Source of Truth:** Stock is always stored in `qte_restante_base` (`pce` or `kg`). Opened cartons automatically display as `X Cartons + Y pce` without extra transfers.
6. **Mandatory Magasin Verification:** Scanning a QR pre-fills a verification card, never blind auto-save—the magasinier must confirm/adjust physical counts, and differences vs. the Bon are flagged as `Écart`.

### C. Poka-Yoke (Error-Prevention) Conditions
7. **Duplicate Scan Protection:** Scanning an already-registered `code_palette` is blocked/warned so stock is never doubled.
8. **Atelier Routing Lock:** At `Sortie`, if `Article.atelier_autorise` does not match `OF.atelier`, the app blocks the exit immediately.
9. **No Negative Stock:** A sortie cannot deduct more than `qte_restante_base` on that pallet line.

### D. Human, Hardware & Operational Factors
10. **Operator Digital Skill Level:** Android screens must stay **2–3 taps max** (`Scan → Check big numbers → Tap + / - or Confirm`), always showing both unit math (`2 Cartons = 144 pce`) to avoid `carton` vs `pce` mistakes.
11. **Non-Compliant Suppliers:** Suppliers who don't print the universal QR format require **pre-printed `PAL-xxxx` sticker rolls** (or a thermal printer) at the dock so every pallet enters the same QR flow.
12. **Damaged / Unreadable QR Labels:** A manual search/entry fallback (`Bon #` or `Palette #`) must always exist so a torn label never stops the dock or production.
13. **SAP Independence (Manual Bridge):** Because there is no digital link to SAP, the app depends on Appro creating the reception in SAP + `Sys-Trac-Sen`, Magasinier typing verified totals from **"Résumé Saisie SAP"** into SAP, and Magasinier entering `N° OF` + `Quantité OF` from SAP when launching production.
14. **Magasin Wi-Fi Stability:** Weak Wi-Fi near racks requires clear retry/error handling on Android scans.
15. **Intentional Step 1 Boundaries:** **FIFO**, **rack/pallet positions**, and **BOM/injection program calculations** are excluded from Step 1 so operators adopt the core workflow fast; they plug in cleanly in Phase 2/3.

---

## 6. Complete End-to-End Walkthrough

1. **Arrival & Reception (`Appro`):** Supplier delivers goods; Appro creates the reception in **SAP** and enters the `Bon de Réception` (`BR-045`) in `Sys-Trac-Sen` (`EN_ATTENTE_TECHNIQUE`). Technique is notified.
2. **Quality Control (`Contrôle Technique`):** Technique inspects via *Gamme de contrôle*. If `NON_CONFORME`, goods go to **Zone Rebut / Quarantaine** (stock entry blocked). If `CONFORME` (`VALIDE_TECHNIQUE`), Magasinier is notified.
3. **Fast QR Counting & SAP Entry (`Magasin`):** Magasinier scans each pallet/caisse QR (or sticks an internal `PAL-xxx` QR), verifies/adjusts counts on the editable card, and uses **"Résumé Saisie SAP"** to enter verified totals into **SAP**. Palettes become `DISPONIBLE`.
4. **OF Creation & Production Sortie (`Magasin` → `Ateliers`):** Magasinier creates `OF` in **SAP**, enters `N° OF + Atelier + Quantité OF` in `Sys-Trac-Sen`, scans the Pallet QR, passes the Atelier routing check, and outputs by **Palette**, **Carton/Sac/Caisse**, or **pce/kg**. `MouvementsSortie` logs `OF + Lot + Qty + Timestamp`.
5. **Production Loops *(Phase 2)*:** `Injection` (Raw Material → Plastic Parts), `Montage` (Purchased + Plastic Parts → Semi-Finis), and `Étalonnage` (Purchased + Semi-Finis → Final Products) each return outputs through **Contrôle Technique → Magasin QR Verify + SAP Entry → Stock Magasin**, with scrap routed to **Rebut**.
6. **Expédition & ISO Traceability Recall:** Validated Final Products ship to the client with their Final Lot #, traceable backwards to every `OF`, `Supplier Lot`, `Bon de Réception`, and `QC Validator`.
