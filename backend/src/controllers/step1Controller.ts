import { Request, Response } from 'express';
import { getPool, sql } from '../config/db';
import { parseUniversalQr } from '../utils/qrParser';

function buildFallbackLot(fournisseur: string, bonId: number): string {
  const codeF = (fournisseur || 'FRN')
    .replace(/[^A-Za-z0-9]/g, '')
    .toUpperCase()
    .slice(0, 6) || 'FRN';
  const d = new Date().toISOString().slice(0, 10).replace(/-/g, '');
  return `INT-${codeF}-${d}-BR${bonId}`;
}

export async function scanPalette(req: Request, res: Response) {
  try {
    const bonId = parseInt(req.params.id, 10);
    if (!bonId) return res.status(400).json({ success: false, error: 'ID bon invalide' });

    const { qr_payload, code_palette: bodyCode, lignes: bodyLignes, scanne_par } = req.body || {};

    let codePalette = String(bodyCode || '').trim();
    let lignes = Array.isArray(bodyLignes) ? bodyLignes : [];

    if ((!codePalette || lignes.length === 0) && qr_payload) {
      const parsed = parseUniversalQr(String(qr_payload));
      if (!parsed) {
        return res.status(400).json({ success: false, error: 'Format QR non reconnu.' });
      }
      if (!codePalette) codePalette = parsed.code_palette;
      if (lignes.length === 0) lignes = parsed.lignes;
    }

    if (!codePalette || lignes.length === 0) {
      return res.status(400).json({ success: false, error: 'Code palette et au moins une ligne article requis.' });
    }

    const pool = await getPool();

    const bonRes = await pool.request()
      .input('id', sql.Int, bonId)
      .query(`SELECT id, numero_reception, fournisseur, statut FROM BonsReception WHERE id = @id`);
    const bon = bonRes.recordset[0];
    if (!bon) return res.status(404).json({ success: false, error: 'Bon de réception introuvable' });

    // Prevent duplicate active palette code
    const dupRes = await pool.request()
      .input('code', sql.NVarChar, codePalette)
      .query(`SELECT id, statut FROM Palettes WHERE code_palette = @code AND statut <> 'SORTIE'`);
    if (dupRes.recordset.length > 0) {
      return res.status(409).json({
        success: false,
        duplicate: true,
        error: `La palette "${codePalette}" est déjà enregistrée en stock actif.`
      });
    }

    const bonLignesRes = await pool.request()
      .input('bon_id', sql.Int, bonId)
      .query(`SELECT id, code_article, designation_article, unite_mesure FROM BonReceptionLignes WHERE bon_reception_id = @bon_id`);
    const bonLignes = bonLignesRes.recordset;

    const paletteStatut = bon.statut === 'NON_CONFORME' ? 'BLOQUE_REBUT' : 'DISPONIBLE';
    const totalBase = lignes.reduce((sum: number, l: any) => {
      const nb = Number(l.nb_emballages ?? 1) || 1;
      const cont = Number(l.contenance_unitaire ?? l.quantite ?? 0) || 0;
      return sum + (l.qte_initiale_base ? Number(l.qte_initiale_base) : nb * cont);
    }, 0);

    const firstArticle = String(lignes[0].article_code || '').trim();
    const firstMatch = bonLignes.find(bl => bl.code_article.trim().toUpperCase() === firstArticle.toUpperCase());

    const palInsert = await pool.request()
      .input('code_palette', sql.NVarChar, codePalette)
      .input('reception_id', sql.Int, bonId)
      .input('reception_ligne_id', sql.Int, firstMatch?.id || null)
      .input('numero_reception', sql.NVarChar, bon.numero_reception)
      .input('article_code', sql.NVarChar, lignes.length > 1 ? 'MIXTE' : firstArticle)
      .input('designation', sql.NVarChar, lignes.length > 1 ? `Palette mixte (${lignes.length} lignes)` : (firstMatch?.designation_article || ''))
      .input('fournisseur', sql.NVarChar, bon.fournisseur || '')
      .input('quantite', sql.Decimal(18, 3), totalBase)
      .input('statut', sql.NVarChar, paletteStatut)
      .input('operateur', sql.NVarChar, scanne_par || 'Magasinier')
      .input('qr', sql.NVarChar, qr_payload ? String(qr_payload) : codePalette)
      .query(`
        INSERT INTO Palettes (
          code_palette, reception_id, reception_ligne_id, numero_reception,
          article_code, designation, fournisseur, quantite, statut,
          date_entree_magasin, operateur_magasin, code_qr_data
        )
        OUTPUT INSERTED.id
        VALUES (
          @code_palette, @reception_id, @reception_ligne_id, @numero_reception,
          @article_code, @designation, @fournisseur, @quantite, @statut,
          GETDATE(), @operateur, @qr
        )
      `);

    const paletteId = palInsert.recordset[0].id;

    for (const item of lignes) {
      const artCode = String(item.article_code || '').trim();
      if (!artCode) continue;
      const matched = bonLignes.find(bl => bl.code_article.trim().toUpperCase() === artCode.toUpperCase());
      const rawLot = String(item.lot_fournisseur || '').trim();
      const lotFourn = rawLot || buildFallbackLot(bon.fournisseur, bonId);
      const lotSource = rawLot ? (item.lot_source || 'FOURNISSEUR') : 'INTERNE';
      const typeEmb = String(item.type_emballage || 'CARTON').trim().toUpperCase();
      const nbEmb = Number(item.nb_emballages ?? 1) || 1;
      const contUnit = Number(item.contenance_unitaire ?? item.quantite ?? 0) || 0;
      const qteBase = item.qte_initiale_base ? Number(item.qte_initiale_base) : nbEmb * contUnit;
      const uniteBase = String(item.unite_base || matched?.unite_mesure || 'pce').trim();

      await pool.request()
        .input('palette_id', sql.Int, paletteId)
        .input('reception_id', sql.Int, bonId)
        .input('reception_ligne_id', sql.Int, matched?.id || null)
        .input('article_code', sql.NVarChar, matched?.code_article || artCode)
        .input('designation', sql.NVarChar, matched?.designation_article || item.designation || '')
        .input('lot_fournisseur', sql.NVarChar, lotFourn)
        .input('lot_source', sql.NVarChar, lotSource)
        .input('type_emballage', sql.NVarChar, typeEmb)
        .input('contenance_unitaire', sql.Decimal(18, 3), contUnit > 0 ? contUnit : 1)
        .input('unite_base', sql.NVarChar, uniteBase)
        .input('qte_init', sql.Decimal(18, 3), qteBase)
        .input('qte_rest', sql.Decimal(18, 3), paletteStatut === 'BLOQUE_REBUT' ? 0 : qteBase)
        .query(`
          INSERT INTO PaletteLignes (
            palette_id, reception_id, reception_ligne_id, article_code, designation,
            lot_fournisseur, lot_source, type_emballage, contenance_unitaire, unite_base,
            qte_initiale_base, qte_restante_base
          ) VALUES (
            @palette_id, @reception_id, @reception_ligne_id, @article_code, @designation,
            @lot_fournisseur, @lot_source, @type_emballage, @contenance_unitaire, @unite_base,
            @qte_init, @qte_rest
          )
        `);
    }

    return res.status(201).json({
      success: true,
      palette_id: paletteId,
      code_palette: codePalette,
      statut: paletteStatut,
      quantite_totale: totalBase
    });
  } catch (error: any) {
    console.error('Error in scanPalette:', error);
    return res.status(500).json({ success: false, error: error.message });
  }
}

export async function getSapSummary(req: Request, res: Response) {
  try {
    const bonId = parseInt(req.params.id, 10);
    if (!bonId) return res.status(400).json({ success: false, error: 'ID bon invalide' });

    const pool = await getPool();
    const result = await pool.request()
      .input('bon_id', sql.Int, bonId)
      .query(`
        SELECT
          bl.code_article,
          MAX(bl.designation_article) AS designation_article,
          MAX(bl.unite_mesure) AS unite_mesure,
          SUM(bl.quantite_attendue) AS quantite_attendue,
          COALESCE((
            SELECT SUM(pl.qte_initiale_base)
            FROM PaletteLignes pl
            WHERE pl.reception_id = @bon_id AND UPPER(LTRIM(RTRIM(pl.article_code))) = UPPER(LTRIM(RTRIM(bl.code_article)))
          ), 0) AS quantite_scannee_palettes,
          COALESCE((
            SELECT SUM(c.quantite)
            FROM Caisses c
            WHERE c.reception_id = @bon_id AND UPPER(LTRIM(RTRIM(c.article_code))) = UPPER(LTRIM(RTRIM(bl.code_article)))
          ), 0) AS quantite_scannee_caisses
        FROM BonReceptionLignes bl
        WHERE bl.bon_reception_id = @bon_id
        GROUP BY bl.code_article
        ORDER BY bl.code_article ASC
      `);

    const summary = result.recordset.map((r: any) => {
      const scannee = Number(r.quantite_scannee_palettes) > 0
        ? Number(r.quantite_scannee_palettes)
        : Number(r.quantite_scannee_caisses);
      const attendue = Number(r.quantite_attendue) || 0;
      return {
        code_article: r.code_article,
        designation_article: r.designation_article,
        unite_mesure: r.unite_mesure || 'pce',
        quantite_attendue: attendue,
        quantite_verifiee: scannee,
        ecart: scannee - attendue
      };
    });

    return res.json({ success: true, summary });
  } catch (error: any) {
    console.error('Error in getSapSummary:', error);
    return res.status(500).json({ success: false, error: error.message });
  }
}

export async function getPaletteByCode(req: Request, res: Response) {
  try {
    const code = decodeURIComponent(String(req.params.code || '')).trim();
    if (!code) return res.status(400).json({ success: false, error: 'Code palette requis' });

    const pool = await getPool();
    const palRes = await pool.request()
      .input('code', sql.NVarChar, code)
      .query(`SELECT TOP 1 * FROM Palettes WHERE code_palette = @code ORDER BY id DESC`);

    const palette = palRes.recordset[0];
    if (!palette) return res.status(404).json({ success: false, error: `Palette "${code}" introuvable.` });

    const lignesRes = await pool.request()
      .input('pid', sql.Int, palette.id)
      .query(`
        SELECT pl.*, a.atelier_autorise
        FROM PaletteLignes pl
        LEFT JOIN Articles a ON UPPER(LTRIM(RTRIM(a.code))) = UPPER(LTRIM(RTRIM(pl.article_code)))
        WHERE pl.palette_id = @pid
        ORDER BY pl.id ASC
      `);

    return res.json({ success: true, palette: { ...palette, lignes: lignesRes.recordset } });
  } catch (error: any) {
    console.error('Error in getPaletteByCode:', error);
    return res.status(500).json({ success: false, error: error.message });
  }
}

export async function getOrdresFabrication(req: Request, res: Response) {
  try {
    const pool = await getPool();
    const result = await pool.request().query(`
      SELECT o.*,
        COALESCE((SELECT SUM(m.qte_base_sortie) FROM MouvementsSortie m WHERE m.of_id = o.id), 0) AS qte_sortie_totale,
        (SELECT COUNT(*) FROM MouvementsSortie m WHERE m.of_id = o.id) AS nb_sorties
      FROM OrdresFabrication o
      ORDER BY CASE WHEN o.statut = 'EN_COURS' THEN 0 ELSE 1 END, o.date_creation DESC, o.id DESC
    `);
    return res.json({ success: true, ofs: result.recordset });
  } catch (error: any) {
    console.error('Error in getOrdresFabrication:', error);
    return res.status(500).json({ success: false, error: error.message });
  }
}

export async function createOrdreFabrication(req: Request, res: Response) {
  try {
    const { numero_of, atelier, quantite_of, unite, cree_par } = req.body || {};
    if (!numero_of || !atelier || !quantite_of) {
      return res.status(400).json({ success: false, error: 'N° OF, Atelier et Quantité requis.' });
    }

    const cleanOf = String(numero_of).trim().toUpperCase();
    const pool = await getPool();
    const dup = await pool.request()
      .input('num', sql.NVarChar, cleanOf)
      .query(`SELECT id FROM OrdresFabrication WHERE numero_of = @num`);
    if (dup.recordset.length > 0) {
      return res.status(409).json({ success: false, error: `L'OF "${cleanOf}" existe déjà.` });
    }

    const inserted = await pool.request()
      .input('num', sql.NVarChar, cleanOf)
      .input('atelier', sql.NVarChar, String(atelier).trim())
      .input('qte', sql.Decimal(18, 3), Number(quantite_of))
      .input('unite', sql.NVarChar, String(unite || 'pce').trim())
      .input('cree_par', sql.NVarChar, String(cree_par || 'Magasinier').trim())
      .query(`
        INSERT INTO OrdresFabrication (numero_of, atelier, quantite_of, unite, statut, cree_par, date_creation)
        OUTPUT INSERTED.*
        VALUES (@num, @atelier, @qte, @unite, 'EN_COURS', @cree_par, GETDATE())
      `);

    return res.status(201).json({ success: true, of: inserted.recordset[0] });
  } catch (error: any) {
    console.error('Error in createOrdreFabrication:', error);
    return res.status(500).json({ success: false, error: error.message });
  }
}

export async function updateOrdreFabricationStatut(req: Request, res: Response) {
  try {
    const id = parseInt(req.params.id, 10);
    const { statut } = req.body || {};
    const pool = await getPool();
    await pool.request()
      .input('id', sql.Int, id)
      .input('statut', sql.NVarChar, String(statut || 'CLOTURE').trim())
      .query(`UPDATE OrdresFabrication SET statut = @statut WHERE id = @id`);
    return res.json({ success: true });
  } catch (error: any) {
    console.error('Error in updateOrdreFabricationStatut:', error);
    return res.status(500).json({ success: false, error: error.message });
  }
}

function isAtelierAllowed(atelierAutorise: string | null | undefined, targetAtelier: string): boolean {
  if (!atelierAutorise || !atelierAutorise.trim()) return true;
  const norm = atelierAutorise.trim().toLowerCase();
  if (norm === 'tous' || norm === 'all') return true;
  return norm.split(',').map(s => s.trim()).includes(targetAtelier.trim().toLowerCase());
}

export async function createSortie(req: Request, res: Response) {
  try {
    const {
      of_id,
      numero_of,
      atelier_destination,
      palette_id,
      code_palette,
      palette_ligne_id,
      mode_sortie,
      quantite,
      operateur
    } = req.body || {};

    if (!atelier_destination) {
      return res.status(400).json({ success: false, error: 'Atelier de destination requis.' });
    }

    const pool = await getPool();

    // Resolve Palette
    let palId = palette_id ? Number(palette_id) : 0;
    if (!palId && code_palette) {
      const pRes = await pool.request()
        .input('code', sql.NVarChar, String(code_palette).trim())
        .query(`SELECT TOP 1 id FROM Palettes WHERE code_palette = @code ORDER BY id DESC`);
      palId = pRes.recordset[0]?.id || 0;
    }
    if (!palId) {
      return res.status(404).json({ success: false, error: 'Palette introuvable.' });
    }

    const palInfoRes = await pool.request()
      .input('pid', sql.Int, palId)
      .query(`SELECT id, code_palette, statut FROM Palettes WHERE id = @pid`);
    const palInfo = palInfoRes.recordset[0];
    if (!palInfo || palInfo.statut === 'BLOQUE_REBUT' || palInfo.statut === 'SORTIE') {
      return res.status(400).json({ success: false, error: `Palette non disponible pour sortie (statut: ${palInfo?.statut || 'INCONNU'}).` });
    }

    const lignesRes = await pool.request()
      .input('pid', sql.Int, palId)
      .query(`
        SELECT pl.*, a.atelier_autorise
        FROM PaletteLignes pl
        LEFT JOIN Articles a ON UPPER(LTRIM(RTRIM(a.code))) = UPPER(LTRIM(RTRIM(pl.article_code)))
        WHERE pl.palette_id = @pid AND pl.qte_restante_base > 0
      `);
    const activeLignes = lignesRes.recordset;
    if (activeLignes.length === 0) {
      return res.status(400).json({ success: false, error: 'Cette palette est déjà vide.' });
    }

    const mode = String(mode_sortie || 'EMBALLAGE').toUpperCase();
    const targetLines = mode === 'PALETTE'
      ? activeLignes
      : activeLignes.filter((l: any) => l.id === Number(palette_ligne_id));

    if (targetLines.length === 0) {
      return res.status(400).json({ success: false, error: 'Ligne palette introuvable ou déjà vide.' });
    }

    // Poka-Yoke: validate Atelier for every line being exited before mutating
    for (const line of targetLines) {
      if (!isAtelierAllowed(line.atelier_autorise, atelier_destination)) {
        return res.status(400).json({
          success: false,
          atelier_blocked: true,
          error: `Blocage Atelier : l'article "${line.article_code}" est réservé à "${line.atelier_autorise}", sortie vers "${atelier_destination}" interdite.`
        });
      }
    }

    const opName = String(operateur || 'Magasinier').trim();

    for (const line of targetLines) {
      const rest = Number(line.qte_restante_base) || 0;
      const cont = Number(line.contenance_unitaire) || 1;
      let qteBase = 0;
      let qteEmb: number | null = null;

      if (mode === 'PALETTE') {
        qteBase = rest;
        qteEmb = cont > 0 ? rest / cont : null;
      } else if (mode === 'EMBALLAGE') {
        const embCount = Number(quantite) || 0;
        if (embCount <= 0) return res.status(400).json({ success: false, error: 'Quantité emballage invalide.' });
        qteEmb = embCount;
        qteBase = embCount * cont;
      } else {
        qteBase = Number(quantite) || 0;
        if (qteBase <= 0) return res.status(400).json({ success: false, error: 'Quantité de sortie invalide.' });
      }

      if (qteBase > rest + 0.001) {
        return res.status(400).json({
          success: false,
          error: `Stock insuffisant sur ${line.article_code} (${rest} ${line.unite_base} restants).`
        });
      }

      const newRest = Math.max(0, rest - qteBase);

      await pool.request()
        .input('lid', sql.Int, line.id)
        .input('new_rest', sql.Decimal(18, 3), newRest)
        .query(`UPDATE PaletteLignes SET qte_restante_base = @new_rest WHERE id = @lid`);

      await pool.request()
        .input('of_id', sql.Int, of_id ? Number(of_id) : null)
        .input('num_of', sql.NVarChar, numero_of ? String(numero_of).trim().toUpperCase() : null)
        .input('pid', sql.Int, palId)
        .input('lid', sql.Int, line.id)
        .input('art', sql.NVarChar, line.article_code)
        .input('lot', sql.NVarChar, line.lot_fournisseur)
        .input('atelier', sql.NVarChar, String(atelier_destination).trim())
        .input('mode', sql.NVarChar, mode)
        .input('qte_emb', sql.Decimal(18, 3), qteEmb)
        .input('qte_base', sql.Decimal(18, 3), qteBase)
        .input('unite', sql.NVarChar, line.unite_base || 'pce')
        .input('op', sql.NVarChar, opName)
        .query(`
          INSERT INTO MouvementsSortie (
            of_id, numero_of, palette_id, palette_ligne_id, article_code,
            lot_fournisseur, atelier_destination, mode_sortie, qte_emballage_sortie,
            qte_base_sortie, unite_base, operateur, date_sortie
          ) VALUES (
            @of_id, @num_of, @pid, @lid, @art,
            @lot, @atelier, @mode, @qte_emb,
            @qte_base, @unite, @op, GETDATE()
          )
        `);
    }

    // Recompute Palette remaining qty & status
    const remRes = await pool.request()
      .input('pid', sql.Int, palId)
      .query(`SELECT COALESCE(SUM(qte_restante_base), 0) AS total_rest FROM PaletteLignes WHERE palette_id = @pid`);
    const totalRest = Number(remRes.recordset[0]?.total_rest) || 0;
    const newPalStatut = totalRest <= 0.001 ? 'SORTIE' : 'PARTIELLE';

    await pool.request()
      .input('pid', sql.Int, palId)
      .input('statut', sql.NVarChar, newPalStatut)
      .input('qte', sql.Decimal(18, 3), totalRest)
      .query(`UPDATE Palettes SET statut = @statut, quantite = @qte WHERE id = @pid`);

    return res.json({
      success: true,
      palette_id: palId,
      nouveau_statut: newPalStatut,
      quantite_restante: totalRest
    });
  } catch (error: any) {
    console.error('Error in createSortie:', error);
    return res.status(500).json({ success: false, error: error.message });
  }
}

export async function getSorties(req: Request, res: Response) {
  try {
    const pool = await getPool();
    const result = await pool.request().query(`
      SELECT TOP 200 m.*, p.code_palette
      FROM MouvementsSortie m
      LEFT JOIN Palettes p ON p.id = m.palette_id
      ORDER BY m.date_sortie DESC, m.id DESC
    `);
    return res.json({ success: true, sorties: result.recordset });
  } catch (error: any) {
    console.error('Error in getSorties:', error);
    return res.status(500).json({ success: false, error: error.message });
  }
}

export async function cancelTechnique(req: Request, res: Response) {
  try {
    const bonId = parseInt(req.params.id, 10);
    const { user_id, user_nom, role } = req.body || {};
    if (!bonId) return res.status(400).json({ success: false, error: 'ID bon invalide' });

    const pool = await getPool();
    const bonRes = await pool.request()
      .input('id', sql.Int, bonId)
      .query(`SELECT id, statut FROM BonsReception WHERE id = @id`);
    const bon = bonRes.recordset[0];
    if (!bon) return res.status(404).json({ success: false, error: 'Bon introuvable' });

    if (bon.statut === 'VALIDE_MAGASIN' || bon.statut === 'ECART_MAGASIN') {
      return res.status(400).json({
        success: false,
        error: "Annulez d'abord la réception Magasin avant d'annuler le Contrôle Technique."
      });
    }

    await pool.request().input('id', sql.Int, bonId).query(`
      UPDATE BonsReception
      SET statut = 'EN_ATTENTE_TECHNIQUE',
          decision_technique = NULL,
          remarques_technique = NULL,
          date_validation_technique = NULL,
          valideur_technique_id = NULL,
          duree_jours_technique = NULL
      WHERE id = @id;

      UPDATE BonReceptionLignes
      SET statut_technique = 'EN_ATTENTE',
          remarques_technique = NULL,
          defauts_trouves = 0,
          date_controle_technique = NULL,
          controleur_technique_id = NULL
      WHERE bon_reception_id = @id;
    `);

    await pool.request()
      .input('bon_id', sql.Int, bonId)
      .input('uid', sql.Int, user_id || null)
      .input('unom', sql.NVarChar, user_nom || 'Contrôle Technique')
      .input('urole', sql.NVarChar, role || 'technique')
      .query(`
        INSERT INTO HistoriqueTracabilite (bon_reception_id, action, details, effectue_par_id, effectue_par_nom, role_utilisateur, timestamp)
        VALUES (@bon_id, 'ANNULATION_TECHNIQUE', 'Contrôle technique annulé pour nouveau contrôle.', @uid, @unom, @urole, GETDATE())
      `);

    return res.json({ success: true, message: 'Contrôle technique annulé.' });
  } catch (error: any) {
    console.error('Error in cancelTechnique:', error);
    return res.status(500).json({ success: false, error: error.message });
  }
}

export async function cancelMagasin(req: Request, res: Response) {
  try {
    const bonId = parseInt(req.params.id, 10);
    const { user_id, user_nom, role } = req.body || {};
    if (!bonId) return res.status(400).json({ success: false, error: 'ID bon invalide' });

    const pool = await getPool();
    const bonRes = await pool.request()
      .input('id', sql.Int, bonId)
      .query(`SELECT id, statut, decision_technique FROM BonsReception WHERE id = @id`);
    const bon = bonRes.recordset[0];
    if (!bon) return res.status(404).json({ success: false, error: 'Bon introuvable' });

    // Block if any palette from this reception already has Atelier sorties
    const usedRes = await pool.request()
      .input('id', sql.Int, bonId)
      .query(`
        SELECT TOP 1 m.id
        FROM MouvementsSortie m
        INNER JOIN Palettes p ON p.id = m.palette_id
        WHERE p.reception_id = @id
      `);
    if (usedRes.recordset.length > 0) {
      return res.status(400).json({
        success: false,
        error: "Impossible d'annuler : des sorties Atelier ont déjà été effectuées sur cette réception."
      });
    }

    const restoredStatut = bon.decision_technique ? 'VALIDE_TECHNIQUE' : 'EN_ATTENTE_TECHNIQUE';

    await pool.request()
      .input('id', sql.Int, bonId)
      .input('statut', sql.NVarChar, restoredStatut)
      .query(`
        DELETE FROM Palettes WHERE reception_id = @id;

        UPDATE BonsReception
        SET statut = @statut,
            decision_magasin = NULL,
            remarques_magasin = NULL,
            date_validation_magasin = NULL,
            valideur_magasin_id = NULL,
            duree_jours_totale = NULL
        WHERE id = @id;

        UPDATE BonReceptionLignes
        SET statut_magasin = 'EN_ATTENTE',
            quantite_recue_magasin = NULL,
            remarques_magasin = NULL,
            date_controle_magasin = NULL,
            controleur_magasin_id = NULL
        WHERE bon_reception_id = @id;
      `);

    await pool.request()
      .input('bon_id', sql.Int, bonId)
      .input('uid', sql.Int, user_id || null)
      .input('unom', sql.NVarChar, user_nom || 'Magasinier')
      .input('urole', sql.NVarChar, role || 'magasin')
      .query(`
        INSERT INTO HistoriqueTracabilite (bon_reception_id, action, details, effectue_par_id, effectue_par_nom, role_utilisateur, timestamp)
        VALUES (@bon_id, 'ANNULATION_MAGASIN', 'Réception magasin annulée pour recomptage.', @uid, @unom, @urole, GETDATE())
      `);

    return res.json({ success: true, message: 'Réception magasin annulée.' });
  } catch (error: any) {
    console.error('Error in cancelMagasin:', error);
    return res.status(500).json({ success: false, error: error.message });
  }
}
