-- =====================================================================
-- SystemTracabilie - Step 1 Traceability Migration
-- Adds flexible packaging, Atelier routing, multi-line Palettes,
-- lightweight OrdresFabrication (OF), and MouvementsSortie.
-- =====================================================================

USE [SystemTracabilie];
GO

-- 1. Extend Articles
IF COL_LENGTH('dbo.Articles', 'type_emballage_defaut') IS NULL
    ALTER TABLE [dbo].[Articles] ADD [type_emballage_defaut] NVARCHAR(30) NULL;
IF COL_LENGTH('dbo.Articles', 'contenance_defaut') IS NULL
    ALTER TABLE [dbo].[Articles] ADD [contenance_defaut] DECIMAL(18, 3) NULL;
IF COL_LENGTH('dbo.Articles', 'atelier_autorise') IS NULL
    ALTER TABLE [dbo].[Articles] ADD [atelier_autorise] NVARCHAR(50) NULL;
GO

-- 2. PaletteLignes (Multi-article / Mixed-material / Variable packaging per Palette)
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[PaletteLignes]') AND type in (N'U'))
BEGIN
    CREATE TABLE [dbo].[PaletteLignes] (
        [id] INT IDENTITY(1,1) PRIMARY KEY,
        [palette_id] INT NOT NULL FOREIGN KEY REFERENCES [dbo].[Palettes]([id]) ON DELETE CASCADE,
        [reception_id] INT NULL,
        [reception_ligne_id] INT NULL,
        [article_code] NVARCHAR(50) NOT NULL,
        [designation] NVARCHAR(250) NULL,
        [lot_fournisseur] NVARCHAR(100) NOT NULL,
        [lot_source] NVARCHAR(20) NOT NULL DEFAULT 'FOURNISSEUR',
        [type_emballage] NVARCHAR(30) NOT NULL DEFAULT 'CARTON',
        [contenance_unitaire] DECIMAL(18, 3) NOT NULL DEFAULT 1,
        [unite_base] NVARCHAR(20) NOT NULL DEFAULT 'pce',
        [qte_initiale_base] DECIMAL(18, 3) NOT NULL,
        [qte_restante_base] DECIMAL(18, 3) NOT NULL,
        [date_creation] DATETIME DEFAULT GETDATE()
    );
END
GO

-- 3. OrdresFabrication (Lightweight OF created from SAP by Magasinier)
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[OrdresFabrication]') AND type in (N'U'))
BEGIN
    CREATE TABLE [dbo].[OrdresFabrication] (
        [id] INT IDENTITY(1,1) PRIMARY KEY,
        [numero_of] NVARCHAR(50) NOT NULL UNIQUE,
        [atelier] NVARCHAR(50) NOT NULL,
        [quantite_of] DECIMAL(18, 3) NOT NULL,
        [unite] NVARCHAR(20) NOT NULL DEFAULT 'pce',
        [statut] NVARCHAR(30) NOT NULL DEFAULT 'EN_COURS',
        [cree_par] NVARCHAR(100) NULL,
        [date_creation] DATETIME DEFAULT GETDATE()
    );
END
GO

-- 4. MouvementsSortie (Audit & Lot Traceability on Output to Ateliers)
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[MouvementsSortie]') AND type in (N'U'))
BEGIN
    CREATE TABLE [dbo].[MouvementsSortie] (
        [id] INT IDENTITY(1,1) PRIMARY KEY,
        [of_id] INT NULL FOREIGN KEY REFERENCES [dbo].[OrdresFabrication]([id]),
        [numero_of] NVARCHAR(50) NULL,
        [palette_id] INT NOT NULL FOREIGN KEY REFERENCES [dbo].[Palettes]([id]),
        [palette_ligne_id] INT NOT NULL FOREIGN KEY REFERENCES [dbo].[PaletteLignes]([id]),
        [article_code] NVARCHAR(50) NOT NULL,
        [lot_fournisseur] NVARCHAR(100) NOT NULL,
        [atelier_destination] NVARCHAR(50) NOT NULL,
        [mode_sortie] NVARCHAR(30) NOT NULL,
        [qte_emballage_sortie] DECIMAL(18, 3) NULL,
        [qte_base_sortie] DECIMAL(18, 3) NOT NULL,
        [unite_base] NVARCHAR(20) NOT NULL DEFAULT 'pce',
        [operateur] NVARCHAR(100) NULL,
        [date_sortie] DATETIME DEFAULT GETDATE()
    );
END
GO

-- 5. Backfill existing Palettes into PaletteLignes if missing
INSERT INTO [dbo].[PaletteLignes] (
    palette_id, reception_id, reception_ligne_id, article_code, designation,
    lot_fournisseur, lot_source, type_emballage, contenance_unitaire, unite_base,
    qte_initiale_base, qte_restante_base
)
SELECT p.id, p.reception_id, p.reception_ligne_id,
       COALESCE(p.article_code, ''), COALESCE(p.designation, ''),
       'LOT-LEGACY', 'INTERNE', 'CARTON', 1, 'pce',
       COALESCE(p.quantite, 0),
       CASE WHEN p.statut = 'SORTIE' THEN 0 ELSE COALESCE(p.quantite, 0) END
FROM [dbo].[Palettes] p
WHERE NOT EXISTS (SELECT 1 FROM [dbo].[PaletteLignes] pl WHERE pl.palette_id = p.id);
GO
