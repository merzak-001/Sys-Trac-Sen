export interface ParsedQrLine {
  article_code: string;
  lot_fournisseur: string;
  lot_source: 'FOURNISSEUR' | 'INTERNE';
  type_emballage: string;
  nb_emballages: number;
  contenance_unitaire: number;
  unite_base: string;
}

export interface ParsedUniversalQr {
  code_palette: string;
  lignes: ParsedQrLine[];
}

function parseLineFields(parts: string[]): ParsedQrLine | null {
  if (parts.length < 3) return null;
  const article_code = parts[0].trim();
  if (!article_code) return null;

  // Format: ARTICLE|LOT|TYPE_EMB|NB_EMB|QTE_PAR_EMB|UNITE
  if (parts.length >= 6) {
    const lot = parts[1].trim();
    const nb = parseFloat(parts[3]) || 1;
    const cont = parseFloat(parts[4]) || 1;
    return {
      article_code,
      lot_fournisseur: lot,
      lot_source: lot ? 'FOURNISSEUR' : 'INTERNE',
      type_emballage: (parts[2].trim() || 'CARTON').toUpperCase(),
      nb_emballages: nb,
      contenance_unitaire: cont,
      unite_base: parts[5].trim() || 'pce'
    };
  }

  // Legacy 3-4 part format: ARTICLE;LOT;QUANTITY;CAISSE_ID
  const lot = parts[1].trim();
  const qty = parseFloat(parts[2]) || 0;
  return {
    article_code,
    lot_fournisseur: lot,
    lot_source: lot ? 'FOURNISSEUR' : 'INTERNE',
    type_emballage: 'CAISSE',
    nb_emballages: 1,
    contenance_unitaire: qty,
    unite_base: 'pce'
  };
}

/**
 * Parses single-line pallet QR (PAL_ID|ART|LOT|EMB|NB|QTE|UNITE),
 * multi-line mixed-pallet QR (PAL_ID on line 1 + item lines),
 * or legacy JSON / semicolon-delimited caisse QR.
 */
export function parseUniversalQr(raw: string): ParsedUniversalQr | null {
  if (!raw || typeof raw !== 'string') return null;
  const clean = raw.trim();
  if (!clean) return null;

  if (clean.startsWith('{') && clean.endsWith('}')) {
    try {
      const j = JSON.parse(clean);
      const code_palette = String(j.code_palette || j.palette || j.caisse || j.code_caisse || `PAL-${Date.now().toString().slice(-6)}`).trim();
      const rawLines = Array.isArray(j.lignes) ? j.lignes : [j];
      const lignes: ParsedQrLine[] = rawLines
        .map((item: any) => {
          const art = String(item.article || item.article_code || item.code || '').trim();
          if (!art) return null;
          const lot = String(item.lot || item.lot_fournisseur || item.numero_lot_fournisseur || '').trim();
          const nb = Number(item.nb_emballages ?? item.nb ?? 1) || 1;
          const cont = Number(item.contenance_unitaire ?? item.quantite ?? item.qty ?? 0) || 0;
          return {
            article_code: art,
            lot_fournisseur: lot,
            lot_source: lot ? 'FOURNISSEUR' : 'INTERNE',
            type_emballage: String(item.type_emballage || 'CARTON').trim().toUpperCase(),
            nb_emballages: nb,
            contenance_unitaire: cont,
            unite_base: String(item.unite_base || item.unite || 'pce').trim()
          } as ParsedQrLine;
        })
        .filter((x): x is ParsedQrLine => x !== null);
      return lignes.length > 0 ? { code_palette, lignes } : null;
    } catch {
      return null;
    }
  }

  const lines = clean.split(/\r?\n/).map(l => l.trim()).filter(Boolean);
  if (lines.length === 0) return null;

  // Multi-line mixed pallet: line 1 is PAL_ID (e.g., "PAL-004" or "PAL|PAL-004")
  if (lines.length > 1) {
    const firstParts = lines[0].split(/[|;]/).map(p => p.trim()).filter(Boolean);
    const code_palette = firstParts.length >= 2 && firstParts[0].toUpperCase() === 'PAL'
      ? firstParts[1]
      : firstParts[0];
    const lignes: ParsedQrLine[] = [];
    for (let i = 1; i < lines.length; i++) {
      const parts = lines[i].split(/[|;]/).map(p => p.trim());
      const parsed = parseLineFields(parts);
      if (parsed) lignes.push(parsed);
    }
    return code_palette && lignes.length > 0 ? { code_palette, lignes } : null;
  }

  // Single line
  const parts = lines[0].split(/[|;]/).map(p => p.trim());
  // 7+ parts: PAL_ID|ARTICLE|LOT|TYPE_EMB|NB_EMB|QTE_PAR_EMB|UNITE
  if (parts.length >= 7) {
    const code_palette = parts[0] || `PAL-${Date.now().toString().slice(-6)}`;
    const line = parseLineFields(parts.slice(1));
    return line ? { code_palette, lignes: [line] } : null;
  }

  // Legacy 3-4 parts: ARTICLE;LOT;QTY;CAISSE_ID
  const legacyLine = parseLineFields(parts);
  if (!legacyLine) return null;
  const code_palette = parts[3] || `PAL-${Date.now().toString().slice(-6)}`;
  return { code_palette, lignes: [legacyLine] };
}
