import React, { useState, useEffect } from 'react';
import { BonReception, User } from '../types';
import { X, Warehouse, CheckCircle2, AlertTriangle, Send, FileCheck2 } from 'lucide-react';

interface MagasinModalProps {
  bon: BonReception | null;
  currentUser: User;
  onClose: () => void;
  onSubmit: (bonId: number, data: any) => Promise<void>;
}

export const MagasinModal: React.FC<MagasinModalProps> = ({
  bon,
  currentUser,
  onClose,
  onSubmit
}) => {
  if (!bon) return null;

  const [remarques, setRemarques] = useState('');
  const [lignes, setLignes] = useState(
    (bon.lignes || []).map((l) => ({
      id: l.id,
      ligne_numero: l.ligne_numero,
      code_article: l.code_article,
      designation_article: l.designation_article,
      quantite_attendue: l.quantite_attendue,
      quantite_recue_magasin: l.quantite_recue_magasin != null ? l.quantite_recue_magasin : l.quantite_attendue,
      unite_mesure: l.unite_mesure,
      remarques_magasin: l.remarques_magasin || ''
    }))
  );
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    setLignes(
      (bon.lignes || []).map((l) => ({
        id: l.id,
        ligne_numero: l.ligne_numero,
        code_article: l.code_article,
        designation_article: l.designation_article,
        quantite_attendue: l.quantite_attendue,
        quantite_recue_magasin: l.quantite_recue_magasin != null ? l.quantite_recue_magasin : l.quantite_attendue,
        unite_mesure: l.unite_mesure,
        remarques_magasin: l.remarques_magasin || ''
      }))
    );
  }, [bon.id, bon.lignes]);

  const handleQtyChange = (idx: number, val: number) => {
    const updated = [...lignes];
    updated[idx].quantite_recue_magasin = val;
    setLignes(updated);
  };

  const handleRemChange = (idx: number, val: string) => {
    const updated = [...lignes];
    updated[idx].remarques_magasin = val;
    setLignes(updated);
  };

  const hasDiscrepancy = lignes.some(
    (l) => Math.abs((Number(l.quantite_recue_magasin) || 0) - Number(l.quantite_attendue)) > 0.001
  );

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    try {
      await onSubmit(bon.id, {
        decision: hasDiscrepancy ? 'AVEC_ECART' : 'CONFORME',
        remarques_magasin: remarques,
        remarques,
        user_id: currentUser.id,
        user_nom: currentUser.full_name,
        lignes
      });
      onClose();
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 bg-slate-900/60 backdrop-blur-sm z-50 flex items-center justify-center p-4 overflow-y-auto">
      <div className="bg-white rounded-2xl shadow-2xl max-w-4xl w-full max-h-[92vh] flex flex-col overflow-hidden border border-slate-200">
        <div className="p-5 border-b border-slate-200 bg-gradient-to-r from-[#0F172A] to-[#1E293B] text-white flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-blue-500/20 flex items-center justify-center text-emerald-400">
              <Warehouse className="w-6 h-6" />
            </div>
            <div>
              <h2 className="text-base font-bold">
                Réception Magasin & Saisie SAP — Bon N° {bon.numero_reception}
              </h2>
              <div className="text-xs text-slate-300 mt-0.5">
                Fournisseur : <strong className="text-white">{bon.fournisseur}</strong> &bull; Tech : <strong className="text-emerald-300">{bon.decision_technique || 'CONFORME'}</strong>
              </div>
            </div>
          </div>
          <button onClick={onClose} className="p-1.5 rounded-lg text-slate-300 hover:text-white hover:bg-white/10 transition">
            <X className="w-5 h-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="flex-1 overflow-y-auto p-6 space-y-5">
          <div className={`p-3.5 rounded-xl border text-xs flex items-center gap-3 ${hasDiscrepancy
            ? 'bg-amber-50 border-amber-300 text-amber-900'
            : 'bg-emerald-50 border-emerald-300 text-emerald-900'
          }`}>
            {hasDiscrepancy ? <AlertTriangle className="w-5 h-5 text-amber-600 shrink-0" /> : <CheckCircle2 className="w-5 h-5 text-emerald-600 shrink-0" />}
            <div>
              {hasDiscrepancy
                ? <span><strong>Écart détecté :</strong> Le bon sera clôturé <strong>« AVEC ÉCART »</strong>.</span>
                : <span><strong>Comptage Conforme :</strong> Les quantités vérifiées correspondent au Bon.</span>}
            </div>
          </div>

          <div className="border border-slate-200 rounded-xl overflow-hidden">
            <table className="w-full text-left text-xs">
              <thead className="bg-slate-50 border-b border-slate-200 text-slate-600 font-bold uppercase text-[11px]">
                <tr>
                  <th className="py-3 px-4">Article</th>
                  <th className="py-3 px-4 text-right">Qté Attendue</th>
                  <th className="py-3 px-4 text-right">Qté Vérifiée (SAP)</th>
                  <th className="py-3 px-4 text-right">Écart</th>
                  <th className="py-3 px-4">Observation</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {lignes.map((l, idx) => {
                  const ecart = (Number(l.quantite_recue_magasin) || 0) - Number(l.quantite_attendue);
                  return (
                    <tr key={l.id || idx} className="hover:bg-slate-50/70">
                      <td className="py-3 px-4">
                        <div className="font-mono font-bold text-[#2563EB]">{l.code_article}</div>
                        <div className="text-[11px] text-slate-500">{l.designation_article}</div>
                      </td>
                      <td className="py-3 px-4 text-right font-semibold text-slate-700 whitespace-nowrap">
                        {l.quantite_attendue} {l.unite_mesure}
                      </td>
                      <td className="py-3 px-4 text-right">
                        <input
                          type="number"
                          step="0.001"
                          min="0"
                          value={l.quantite_recue_magasin}
                          onChange={(e) => handleQtyChange(idx, parseFloat(e.target.value) || 0)}
                          className="w-28 px-2.5 py-1.5 border border-slate-300 rounded-lg text-right font-bold text-slate-800 focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
                        />
                      </td>
                      <td className={`py-3 px-4 text-right font-bold whitespace-nowrap ${
                        Math.abs(ecart) < 0.001 ? 'text-emerald-600' : 'text-red-600'
                      }`}>
                        {ecart > 0 ? `+${ecart}` : ecart} {l.unite_mesure}
                      </td>
                      <td className="py-3 px-4">
                        <input
                          type="text"
                          placeholder="Note éventuelle..."
                          value={l.remarques_magasin}
                          onChange={(e) => handleRemChange(idx, e.target.value)}
                          className="w-full px-2.5 py-1.5 border border-slate-200 rounded-lg text-xs"
                        />
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          {/* Résumé Saisie SAP */}
          <div className="p-4 rounded-xl bg-blue-50/70 border border-blue-200 space-y-2">
            <div className="text-xs font-bold text-[#2563EB] flex items-center gap-1.5">
              <FileCheck2 className="w-4 h-4" />
              Résumé prêt pour saisie SAP
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 text-xs">
              {lignes.map((l, i) => (
                <div key={i} className="bg-white px-3 py-2 rounded-lg border border-blue-100 flex justify-between">
                  <span className="font-mono font-bold text-slate-800">{l.code_article}</span>
                  <span className="font-extrabold text-[#2563EB]">{l.quantite_recue_magasin} {l.unite_mesure}</span>
                </div>
              ))}
            </div>
          </div>

          <div>
            <label className="block text-xs font-bold text-slate-700 mb-1.5">Remarques Magasin</label>
            <textarea
              rows={2}
              value={remarques}
              onChange={(e) => setRemarques(e.target.value)}
              placeholder="Observations générales..."
              className="w-full px-3 py-2 border border-slate-200 rounded-xl text-xs"
            />
          </div>

          <div className="pt-3 border-t border-slate-200 flex justify-end gap-3">
            <button type="button" onClick={onClose} className="px-4 py-2 border border-slate-200 rounded-xl text-xs font-semibold text-slate-600">
              Annuler
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="px-5 py-2 bg-[#2563EB] hover:bg-[#1D4ED8] text-white rounded-xl text-xs font-bold flex items-center gap-2 shadow-sm"
            >
              <Send className="w-4 h-4" />
              {submitting ? 'Validation...' : 'Valider Entrée Magasin'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
