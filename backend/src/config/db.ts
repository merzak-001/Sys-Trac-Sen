import sql from 'mssql';
import dotenv from 'dotenv';
dotenv.config();

let pool: sql.ConnectionPool | null = null;

export async function getPool(): Promise<sql.ConnectionPool> {
  if (pool && pool.connected) {
    return pool;
  }

  const preferredServer = process.env.DB_SERVER || '192.168.1.253';
  const dbName = process.env.DB_NAME || 'SystemTracabilie';
  const dbUser = process.env.DB_USER || 'sa';
  const dbPassword = process.env.DB_PASSWORD || '0000';

  const configs: sql.config[] = [
    // 1. Remote Server 192.168.1.253 via direct TDS
    {
      server: preferredServer,
      port: 1433,
      database: dbName,
      user: dbUser,
      password: dbPassword,
      options: {
        encrypt: false,
        trustServerCertificate: true,
        enableArithAbort: true
      },
      connectionTimeout: 6000,
      requestTimeout: 20000
    },
    // 2. Fallback to 192.168.1.253 without explicit port
    {
      server: '192.168.1.253',
      database: dbName,
      user: dbUser,
      password: dbPassword,
      options: {
        encrypt: false,
        trustServerCertificate: true
      },
      connectionTimeout: 6000,
      requestTimeout: 20000
    },
    // 3. Fallback to Localhost SQLEXPRESS
    {
      server: '127.0.0.1',
      port: 1433,
      database: dbName,
      user: 'sa',
      password: dbPassword,
      options: {
        encrypt: false,
        trustServerCertificate: true
      },
      connectionTimeout: 5000,
      requestTimeout: 20000
    }
  ];

  for (const cfg of configs) {
    try {
      console.log(`[SQL Server] Connecting to ${cfg.server} (Database: ${cfg.database})...`);
      const newPool = new sql.ConnectionPool(cfg);
      await newPool.connect();
      console.log(`[SQL Server] ✅ Connected successfully to ${cfg.server}!`);
      await ensureStep1Schema(newPool);
      pool = newPool;
      return pool;
    } catch (err: any) {
      console.warn(`[SQL Server] ⚠️ Connection failed to ${cfg.server}: ${err?.message || err}`);
    }
  }

  throw new Error('Could not connect to any SQL Server instance. Please check network/credentials.');
}

async function ensureStep1Schema(targetPool: sql.ConnectionPool): Promise<void> {
  try {
    await targetPool.request().query(`
      IF COL_LENGTH('dbo.Articles', 'type_emballage_defaut') IS NULL
        ALTER TABLE [dbo].[Articles] ADD [type_emballage_defaut] NVARCHAR(30) NULL;
      IF COL_LENGTH('dbo.Articles', 'contenance_defaut') IS NULL
        ALTER TABLE [dbo].[Articles] ADD [contenance_defaut] DECIMAL(18, 3) NULL;
      IF COL_LENGTH('dbo.Articles', 'atelier_autorise') IS NULL
        ALTER TABLE [dbo].[Articles] ADD [atelier_autorise] NVARCHAR(50) NULL;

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
    `);
  } catch (err: any) {
    console.warn('[SQL Server] Step 1 schema check warning:', err?.message || err);
  }
}

export { sql };
