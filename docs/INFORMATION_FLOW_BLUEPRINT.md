# Sys-Trac-Sen — Information Flow Blueprint

> [!NOTE]
> **Focus:** While [BLUEPRINT.md](file:///C:/Users/Informatics/.gemini/antigravity/brain/831e2901-62f7-4356-8503-84f6d7f52d88/BLUEPRINT.md) maps the **physical material flow**, this document maps **how information, notifications, statuses, and data move** between **Appro**, **Technique**, **Magasin**, **Ateliers**, **SAP**, and **Sys-Trac-Sen**—eliminating paper handoffs.

---

## 1. Inbound Information Flow (Achats → SAP → Stock)

```mermaid
sequenceDiagram
    autonumber
    actor F as Fournisseur
    actor A as Appro
    participant SAP as SAP
    participant SYS as Sys-Trac-Sen (DB/API)
    actor T as Contrôle Technique
    actor M as Magasinier (Android)

    F->>A: Livraison + Étiquettes QR (ou sans QR)
    A->>SAP: Crée Réception Achat
    A->>SYS: Crée Bon de Réception (Articles + Qtés attendues)
    SYS-->>T: Notification "Nouveau Bon en attente de contrôle"

    Note over T,SYS: Statut = EN_ATTENTE_TECHNIQUE
    T->>SYS: Inspecte (Gamme de contrôle) + Saisit Décision / Défauts
    alt Non-Conforme
        SYS-->>A: Alerte "Lot Non-Conforme / Quarantaine"
        SYS-->>M: Alerte "Entrée bloquée (Non-Conforme)"
    else Conforme / Avec Réserve
        SYS-->>M: Notification "Bon validé Technique — prêt pour comptage"
        Note over M,SYS: Statut = VALIDE_TECHNIQUE
        M->>M: Scanne QR Palettes / Caisses / Sacs (ou saisit si sans QR)
        M->>SYS: Vérifie / Ajuste Qtés comptées + Enregistre Palettes & Lots
        SYS-->>M: Affiche "Résumé Saisie SAP" + Écarts éventuels
        M->>SAP: Saisit les quantités vérifiées en Stock SAP
        SYS-->>A: Notification "Entrée Magasin terminée (Conforme / Écart)"
    end
```

---

## 2. Outbound & Production Loop (Magasin → Ateliers → QC → Magasin)

```mermaid
sequenceDiagram
    autonumber
    actor M as Magasinier (Android)
    participant SYS as Sys-Trac-Sen (DB/API)
    actor AT as Atelier (Injection / Montage / Étalonnage)
    actor T as Contrôle Technique
    participant SAP as SAP

    M->>SYS: Sélectionne Atelier cible + Scanne QR Palette
    SYS->>SYS: Vérifie Article.atelier_autorise == Atelier cible
    alt Mauvais Atelier
        SYS-->>M: Blocage Poka-Yoke ("Article non autorisé pour cet Atelier")
    else Atelier Autorisé
        M->>SYS: Choisit Mode (Palette / Carton-Sac / Unité) + Valide Sortie
        SYS->>SYS: Déduit qte_restante_base + Log MouvementsSortie (Lot + Heure + Atelier)
        M->>AT: Livre Matière / Pièces (avec Palette / Lot)
    end

    Note over AT: Production (consomme Lots entrants -> produit Lot sortant)
    AT->>SYS: Déclare Production / Retour Surplus (Lot produit + Qté)
    SYS-->>T: Notification "Lot Production en attente de contrôle"
    T->>SYS: Contrôle Technique Production (Gamme de contrôle)

    alt Rebut
        SYS-->>M: Trace Rebut (Lot + Motif + Qté)
    else Conforme
        SYS-->>M: Notification "Lot Production validé — prêt pour entrée Magasin"
        M->>SYS: Scanne QR / Vérifie Qté + Entre en Stock Magasin
        SYS-->>M: Affiche "Résumé Saisie SAP"
        M->>SAP: Met à jour Stock SAP (Pièces Plastiques / Semi-Finis / Produits Finis)
    end
```

---

## 3. Lifecycle State Machines

### A. Bon de Réception / Lot Entrant
```mermaid
stateDiagram-v2
    [*] --> EN_ATTENTE_TECHNIQUE : Appro crée le Bon
    EN_ATTENTE_TECHNIQUE --> EN_COURS_TECHNIQUE : Technique démarre contrôle
    EN_COURS_TECHNIQUE --> VALIDE_TECHNIQUE : Conforme / Avec Réserve
    EN_COURS_TECHNIQUE --> NON_CONFORME : Rejet Technique (Quarantaine)
    VALIDE_TECHNIQUE --> VALIDE_MAGASIN : Magasin confirme Qtés (0 écart)
    VALIDE_TECHNIQUE --> ECART_MAGASIN : Magasin confirme avec Écart
```

### B. Palette / Support Physique
```mermaid
stateDiagram-v2
    [*] --> EN_CONTROLE : Scannée à la réception
    EN_CONTROLE --> DISPONIBLE : Technique Conforme + Magasin Validé
    EN_CONTROLE --> BLOQUE_REBUT : Technique Non-Conforme
    DISPONIBLE --> PARTIELLE : Sortie partielle (Cartons / Sacs / pce)
    PARTIELLE --> PARTIELLE : Autre sortie partielle
    PARTIELLE --> SORTIE : qte_restante_base == 0
    DISPONIBLE --> SORTIE : Sortie Palette complète
```

---

## 4. Notification & Action Matrix

| Événement Déclencheur | Destinataire | Canal | Action Attendue |
| :--- | :--- | :--- | :--- |
| **Nouveau Bon créé** (`Appro`) | `Technique` | App / Web | Lancer le contrôle (*Gamme de contrôle*) |
| **Bon validé Conforme** (`Technique`) | `Magasin` | App / Web | Scanner QR, compter et entrer en Stock + SAP |
| **Lot Non-Conforme / Rebut** (`Technique`) | `Appro` + `Magasin` | App / Web | Isoler en Quarantaine / Retour fournisseur |
| **Écart détecté au comptage** (`Magasin`) | `Appro` + `Admin` | App / Web | Traiter l'écart fournisseur / bon |
| **Lot Production terminé** (`Atelier`) | `Technique` | App / Web | Contrôler les pièces / semi-finis / finis |
| **Erreur Atelier à la sortie** (`Magasin`) | `Magasin` (immédiat) | Écran Android | Bloquer la sortie et corriger l'Atelier ou la Palette |

---

## 5. ISO Audit Data Captured at Every Step

| Étape | Données Enregistrées (`Sys-Trac-Sen`) | Utilité ISO / Performance |
| :--- | :--- | :--- |
| **Création Bon (`Appro`)** | `numero_reception`, `fournisseur`, `date_reception`, `cree_par_id`, `quantite_attendue` | Référence commande & délai d'arrivée |
| **Contrôle (`Technique`)** | `decision_technique`, `defauts_trouves`, `remarques_technique`, `controleur_id`, `duree_jours_technique` | Taux de défauts fournisseur & temps d'attente QC |
| **Vérification (`Magasin`)** | `code_palette`, `lot_fournisseur`, `type_emballage`, `contenance_unitaire`, `quantite_recue`, `operateur` | Exactitude stock physique & écarts vs attendu |
| **Sortie (`Magasin → Atelier`)** | `palette_id`, `article_code`, `lot_fournisseur`, `atelier_destination`, `mode_sortie`, `qte_base_sortie`, `timestamp` | Preuve exacte de quel lot est allé dans quel Atelier et à quelle heure |
| **Entrée Production (`Atelier → Stock`)** | `of_numero` / `lot_produit`, `lots_consommes` *(Phase 2)*, `decision_technique`, `qte_conforme`, `qte_rebut` | Généalogie complète jusqu'au produit fini & taux de rebut |
