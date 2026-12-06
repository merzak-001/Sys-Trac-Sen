# Sys-Trac-Sen — Project Blueprint

> [!NOTE]
> **Role of the App:** `Sys-Trac-Sen` is the paperless physical traceability and floor-execution layer alongside **SAP**. SAP remains the administrative/accounting system; `Sys-Trac-Sen` handles fast QR counting, QC gating, pallet/lot stock, atelier routing, and end-to-end ISO 9001 traceability.

---

## 1. Strategic Goals
1. **Full-Chain Lot & Time Traceability:** Know which supplier lot, reception, and timestamp every piece in a final product came from.
2. **Connected Information Flow:** Real-time handoff across `Appro` → `Technique` → `Magasin` → `Ateliers` → `Management`.
3. **Paperless Floor Work:** Replace paper forms, manual counts, and physical stamps with Android QR scanning and 1-tap validations.
4. **Error Elimination (Poka-Yoke):** Auto-calculate packaging math (`Cartons/Sacs ↔ pce/kg`), block duplicate pallet scans, flag `Écarts`, and block wrong-atelier deliveries.
5. **Performance & Quality Visibility:** Track QC waiting times, defect rates, supplier quality, and atelier consumption.
6. **Systematic ISO 9001 Compliance:** Enforced QC hold before stock entry, lot segregation (`Conforme` vs `Rebut`), and immutable audit trails (`Who / What / When`).

---

## 2. End-to-End Factory Flow

```mermaid
flowchart TD
    subgraph IN["1. Entrée Achats"]
        SUP["Achats (Matière 1ère / Pièces Achetées)"]
        APPRO["Appro: Réception SAP + Création Bon"]
        SUP --> APPRO
    end

    subgraph GATE["2. Contrôle & Vérification Magasin"]
        QC["Contrôle Technique (Gamme de contrôle)"]
        MAG["Magasin: Vérif Qté QR + Entrée Stock SAP"]
        REBUT["Zone Rebut / Quarantaine"]
        QC -- "Non-Conforme / Rebut" --> REBUT
        QC -- "Conforme" --> MAG
    end

    subgraph STOCK_ZONE["3. Stock Magasin Central"]
        STOCK[("STOCK MAGASIN\nPalettes / Lots / Emballages")]
    end

    subgraph ATELIERS["4. Production (Ateliers)"]
        INJ["Atelier Injection\n(Matière 1ère -> Pièces Plastiques)"]
        MON["Atelier Montage\n(Pièces Achetées + Plastiques -> Semi-Finis)"]
        ETA["Atelier Étalonnage\n(Pièces Achetées + Semi-Finis -> Produits Finis)"]
    end

    APPRO --> QC
    MAG --> STOCK

    STOCK -- "Matière 1ère (Sacs)" --> INJ
    STOCK -- "Pièces Achetées + Pièces Plastiques" --> MON
    STOCK -- "Pièces Achetées + Semi-Finis" --> ETA

    INJ -- "Pièces Plastiques" --> QC
    MON -- "Semi-Finis" --> QC
    ETA -- "Produits Finis" --> QC

    STOCK -- "Produits Finis Validés" --> EXP["Expédition / Client"]
```

### Key Flow Rules
- **Universal Entry Gate:** Every item entering `Stock Magasin` (from a supplier **or** from `Injection` / `Montage` / `Étalonnage`) passes **Contrôle Technique** → **Magasin QR Qty Verification + SAP Entry**.
- **Controlled Exit Gate:** Every exit from `Stock Magasin` checks `atelier_autorise` on the article and logs `Lot + Qty + Atelier + Timestamp`.

---

## 3. Universal QR & Flexible Packaging Standard

### QR Format (Supplier-Printed & Internal Labels)
- **Single-Article Pallet / Caisse / Sac Group:**
  `PAL_ID|ARTICLE|LOT|TYPE_EMB|NB_EMB|QTE_PAR_EMB|UNITE`
  - Caisse (504 pce): `PAL-001|ART100|LOT24|CAISSE|1|504|pce`
  - Pallet (36 cartons × 72 pce): `PAL-002|ART200|LOT88|CARTON|36|72|pce`
  - Sacs (20 sacs × 25 kg): `PAL-003|MAT01|LOT09|SAC|20|25|kg`
- **Mixed-Material Pallet (Multiple raw materials on 1 pallet):**
  ```text
  PAL-004
  MAT01|LOT09|SAC|20|25|kg
  MAT02|LOT12|SAC|10|25|kg
  ```

### Guardrails for Real-World Variations
- **Variable Box Quantity:** `contenance_defaut` on `Articles` is only a suggestion; each `PaletteLigne` stores its own actual `contenance_unitaire` (editable by the magasinier on scan).
- **Opened Cartons / Partial Picks:** Base stock is stored in `qte_restante_base` (`pce` or `kg`). Taking `15 pce` from a `72 pce` carton automatically displays `35 Cartons + 57 pce (1 carton entamé)`.
- **Magasin Verification:** Scanning opens an editable confirmation card before saving and generates a **"Résumé Saisie SAP"** per Bon.

---

## 4. Data Model Blueprint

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
        string statut
        datetime date_entree
    }

    PALETTE_LIGNES {
        int id PK
        int palette_id FK
        string article_code
        string lot_fournisseur
        string type_emballage
        decimal contenance_unitaire
        string unite_base
        decimal qte_initiale_base
        decimal qte_restante_base
    }

    MOUVEMENTS_SORTIE {
        int id PK
        int palette_id FK
        int palette_ligne_id FK
        string article_code
        string lot_fournisseur
        string atelier_destination
        string mode_sortie
        decimal qte_base_sortie
        string operateur
        datetime date_sortie
    }

    BONS_RECEPTION ||--o{ PALETTES : "reçoit"
    PALETTES ||--|{ PALETTE_LIGNES : "contient"
    ARTICLES ||--o{ PALETTE_LIGNES : "référence"
    PALETTE_LIGNES ||--o{ MOUVEMENTS_SORTIE : "déduit"
```

---

## 5. Phased Implementation Roadmap

| Phase | Scope | Key Deliverables |
| :--- | :--- | :--- |
| **Phase 1 (V1 — Now)** | Inbound, QC, Magasin & Atelier Sortie | Multi-line `Palettes` + `PaletteLignes`, flexible packaging math, editable QR verification + SAP summary, Atelier-protected `Sortie` (`Palette` / `Emballage` / `Unité`). |
| **Phase 2** | Production Lot Linking | Link consumed `MouvementsSortie` lots in `Injection`, `Montage`, and `Étalonnage` to newly produced output lots (`OF` / `Lot Produit`), returning through QC + Magasin. |
| **Phase 3** | Analytics & ISO Audit | Supplier quality scorecards, QC bottleneck KPIs, scrap/écart dashboards, and 1-click forward/backward Lot Traceability Report. |
