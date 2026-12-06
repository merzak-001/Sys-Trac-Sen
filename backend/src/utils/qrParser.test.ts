import assert from 'node:assert/strict';
import { parseUniversalQr } from './qrParser';

// 1. Single-article pallet (36 cartons x 72 pce)
const p1 = parseUniversalQr('PAL-002|ART200|SUP-LOT88|CARTON|36|72|pce');
assert(p1, 'Single pallet QR should parse');
assert.equal(p1.code_palette, 'PAL-002');
assert.equal(p1.lignes.length, 1);
assert.equal(p1.lignes[0].nb_emballages, 36);
assert.equal(p1.lignes[0].contenance_unitaire, 72);
assert.equal(p1.lignes[0].lot_source, 'FOURNISSEUR');

// 2. Mixed raw-material pallet (multi-line)
const p2 = parseUniversalQr('PAL-004\nMAT01|LOT09|SAC|20|25|kg\nMAT02||SAC|10|25|kg');
assert(p2, 'Mixed pallet QR should parse');
assert.equal(p2.code_palette, 'PAL-004');
assert.equal(p2.lignes.length, 2);
assert.equal(p2.lignes[0].unite_base, 'kg');
assert.equal(p2.lignes[1].lot_source, 'INTERNE');

// 3. Legacy semicolon caisse format
const p3 = parseUniversalQr('ART100;LOT24;504;CS-01');
assert(p3, 'Legacy caisse QR should parse');
assert.equal(p3.code_palette, 'CS-01');
assert.equal(p3.lignes[0].contenance_unitaire, 504);

console.log('qrParser tests passed (3/3)');
