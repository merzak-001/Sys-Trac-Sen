import React, { useState, useEffect } from 'react';
import { api } from '../services/api';
import { PaletteItem, PaletteLigne, OrdreFabrication, MouvementSortie, User } from '../types';
import { Pagination, usePagination } from '../components/Pagination';
import {
  Boxes,
  Search,
  RefreshCw,
  QrCode,
  MapPin,
  Clock,
  Layers,
  Edit2,
  ArrowUpRight,
  Plus,
  ClipboardList,
  History,
  AlertTriangle,
  X,
  CheckCircle2
} from 'lucide-react';

interface DisponibleSortiePageProps {
  currentUser: User;
}

function formatPackagingSummary(ligne: PaletteLigne): string {
  const rest = Number(ligne.qte_restante_base) || 0;
  const cont = Number(ligne.contenance_unitaire) || 1;
  const unite = ligne.unite_base || 'pce';
  if (cont <= 1) return `${rest} ${unite}`;
  const full = Math.floor(rest / cont);
  const rem = Number((rest - full * cont).toFixed(3));
  const emb = (ligne.type_emballage || 'CARTON').toLowerCase();
  if (rem > 0) {
    return `${full} ${emb}(s) + ${rem} ${unite} (entamé)`;
  }
  return `${full} ${emb}(s) × ${cont} ${unite}`;
}

export const DisponibleSortiePage: React.FC<DisponibleSortiePageProps> = ({ currentUser }) => {
  const [activeTab, setActiveTab] = useState<'palettes' | 'of' | 'history'>('palettes');
  const [palettes, setPalettes] = useState<PaletteItem[]>([]);
  const [ofs, setOfs] = useState<OrdreFabrication[]>([]);
  const [sorties, setSorties] = useState<MouvementSortie[]>([]);
  const [stats, setStats] = useState({
    total_palettes: 0,
    total_articles: 0,
    total_quantite: 0,
    total_emplacements: 0
  });
  const [emplacements, setEmplacements] = useState<string[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [search, setSearch] = useState('');
  const [selectedEmplacement, setSelectedEmplacement] = useState('');

  // Edit location
  const [editingPalette, setEditingPalette] = useState<PaletteItem | null>(null);
  const [newEmplacement, setNewEmplacement] = useState('');
  const [savingLocation, setSavingLocation] = useState(false);

  // Create OF modal
  const [showOfModal, setShowOfModal] = useState(false);
  const [newOfNum, setNewOfNum] = useState('');
  const [newOfAtelier, setNewOfAtelier] = useState('Montage');
  const [newOfQty, setNewOfQty] = useState('');
  const [newOfUnite, setNewOfUnite] = useState('pce');
  const [savingOf, setSavingOf] = useState(false);

  // Sortie modal
  const [sortiePalette, setSortiePalette] = useState<PaletteItem | null>(null);
  const [selectedOfId, setSelectedOfId] = useState<string>('');
  const [sortieAtelier, setSortieAtelier] = useState('Montage');
  const [selectedLigneId, setSelectedLigneId] = useState<number>(0);
  const [sortieMode, setSortieMode] = useState<'PALETTE' | 'EMBALLAGE' | 'UNITE_BASE'>('EMBALLAGE');
  const [sortieQty, setSortieQty] = useState('1');
  const [sortieError, setSortieError] = useState<string | null>(null);
  const [submittingSortie, setSubmittingSortie] = useState(false);

  const palPag = usePagination(palettes, 15);
  const ofPag = usePagination(ofs, 15);
  const sorPag = usePagination(sorties, 15);

  const fetchAll = async () => {
    try {
      setLoading(true);
      setError(null);
      const [palRes, ofRes, sorRes] = await Promise.all([
        api.getPalettesDisponibles({
          search: search.trim() || undefined,
          emplacement: selectedEmplacement || undefined
        }),
        api.getOrdresFabrication().catch(() => ({ ofs: [] })),
        api.getSorties().catch(() => ({ sorties: [] }))
      ]);
      if (palRes.success) {
        setPalettes(palRes.palettes || []);
        setStats(palRes.stats || stats);
        setEmplacements(palRes.emplacements || []);
      }
      setOfs(ofRes.ofs || []);
      setSorties(sorRes.sorties || []);
    } catch (err: any) {
      setError(err.message || 'Erreur lors du chargement');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    const t = setTimeout(fetchAll, 250);
    return () => clearTimeout(t);
  }, [search, selectedEmplacement]);

  const openSortieModal = (p: PaletteItem) => {
    setSortiePalette(p);
    setSortieError(null);
    const activeLines = (p.lignes || []).filter(l => Number(l.qte_restante_base) > 0);
    setSelectedLigneId(activeLines[0]?.id || 0);
    const firstActiveOf = ofs.find(o => o.statut === 'EN_COURS');
    if (firstActiveOf) {
      setSelectedOfId(String(firstActiveOf.id));
      setSortieAtelier(firstActiveOf.atelier);
    } else {
      setSelectedOfId('');
      setSortieAtelier(activeLines[0]?.atelier_autorise && activeLines[0]?.atelier_autorise !== 'TOUS'
        ? activeLines[0].atelier_autorise
        : 'Montage');
    }
    setSortieMode('EMBALLAGE');
    setSortieQty('1');
  };

  const handleSaveEmplacement = async () => {
    if (!editingPalette) return;
    try {
      setSavingLocation(true);
      await api.updatePalette(editingPalette.id, { emplacement: newEmplacement.trim() || 'Zone Magasin' });
      setEditingPalette(null);
      await fetchAll();
    } catch (err: any) {
      alert(err.message);
    } finally {
      setSavingLocation(false);
    }
  };

  const handleCreateOf = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newOfNum.trim() || !newOfQty) return;
    try {
      setSavingOf(true);
      await api.createOrdreFabrication({
        numero_of: newOfNum.trim(),
        atelier: newOfAtelier,
        quantite_of: Number(newOfQty),
        unite: newOfUnite,
        cree_par: currentUser.full_name
      });
      setShowOfModal(false);
      setNewOfNum('');
      setNewOfQty('');
      await fetchAll();
    } catch (err: any) {
      alert(err.message);
    } finally {
      setSavingOf(false);
    }
  };

  const handleConfirmSortie = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!sortiePalette) return;
    setSortieError(null);
    try {
      setSubmittingSortie(true);
      const chosenOf = ofs.find(o => String(o.id) === selectedOfId);
      await api.createSortie({
        of_id: chosenOf ? chosenOf.id : null,
        numero_of: chosenOf ? chosenOf.numero_of : null,
        atelier_destination: sortieAtelier,
        palette_id: sortiePalette.id,
        palette_ligne_id: selectedLigneId,
        mode_sortie: sortieMode,
        quantite: sortieMode === 'PALETTE' ? undefined : Number(sortieQty),
        operateur: currentUser.full_name
      });
      setSortiePalette(null);
      await fetchAll();
    } catch (err: any) {
      setSortieError(err.message || 'Erreur lors de la sortie');
    } finally {
      setSubmittingSortie(false);
    }
  };

  const selectedLineObj = sortiePalette?.lignes?.find(l => l.id === selectedLigneId);

  return (
    <div className="p-6 max-w-7xl mx-auto space-y-6">
      {/* Enterprise Header */}
      <div className="bg-gradient-to-r from-[#2563EB] to-[#1D4ED8] text-white rounded-2xl p-6 shadow-md border border-blue-900/40 flex flex-col md:flex-row items-start md:items-center justify-between gap-4">
        <div>
          <div className="flex items-center gap-2.5">
            <span className="p-2 rounded-xl bg-white/15 text-emerald-300">
              <Boxes className="w-6 h-6" />
            </span>
            <h2 className="text-xl font-bold tracking-tight">
              Stock Magasin, OF & Sorties Ateliers
            </h2>
          </div>
          <p className="text-blue-100 text-xs sm:text-sm mt-1.5 max-w-2xl">
            Palettes multi-articles, suivi des Ordres de Fabrication (OF) saisis depuis SAP, et sorties contrôlées par Atelier.
          </p>
        </div>

        <div className="flex items-center gap-2.5">
          <button
            onClick={() => setShowOfModal(true)}
            className="flex items-center gap-1.5 px-4 py-2 bg-emerald-500 hover:bg-emerald-600 text-white rounded-xl text-xs font-semibold transition shadow-sm"
          >
            <Plus className="w-4 h-4" />
            Nouvel OF (SAP)
          </button>
          <button
            onClick={fetchAll}
            disabled={loading}
            className="flex items-center gap-2 px-4 py-2 bg-white/15 hover:bg-white/25 rounded-xl text-xs font-semibold transition"
          >
            <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
            Actualiser
          </button>
        </div>
      </div>

      {/* KPI Cards */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm">
          <div className="text-2xl font-bold text-[#2563EB]">{stats.total_palettes}</div>
          <div className="text-xs text-slate-500 font-medium">Palettes Actives</div>
        </div>
        <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm">
          <div className="text-2xl font-bold text-emerald-600">{Number(stats.total_quantite).toLocaleString('fr-FR')}</div>
          <div className="text-xs text-slate-500 font-medium">Unités Base en Stock</div>
        </div>
        <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm">
          <div className="text-2xl font-bold text-slate-800">{ofs.filter(o => o.statut === 'EN_COURS').length}</div>
          <div className="text-xs text-slate-500 font-medium">OF En Cours</div>
        </div>
        <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm">
          <div className="text-2xl font-bold text-amber-600">{sorties.length}</div>
          <div className="text-xs text-slate-500 font-medium">Mouvements de Sortie</div>
        </div>
      </div>

      {/* Sub-Tabs */}
      <div className="flex items-center gap-2 border-b border-slate-200">
        <button
          onClick={() => setActiveTab('palettes')}
          className={`px-4 py-2.5 text-xs font-bold flex items-center gap-2 border-b-2 transition ${
            activeTab === 'palettes' ? 'border-[#2563EB] text-[#2563EB]' : 'border-transparent text-slate-500 hover:text-slate-700'
          }`}
        >
          <Layers className="w-4 h-4" />
          Palettes en Stock ({palettes.length})
        </button>
        <button
          onClick={() => setActiveTab('of')}
          className={`px-4 py-2.5 text-xs font-bold flex items-center gap-2 border-b-2 transition ${
            activeTab === 'of' ? 'border-[#2563EB] text-[#2563EB]' : 'border-transparent text-slate-500 hover:text-slate-700'
          }`}
        >
          <ClipboardList className="w-4 h-4" />
          Ordres de Fabrication ({ofs.length})
        </button>
        <button
          onClick={() => setActiveTab('history')}
          className={`px-4 py-2.5 text-xs font-bold flex items-center gap-2 border-b-2 transition ${
            activeTab === 'history' ? 'border-[#2563EB] text-[#2563EB]' : 'border-transparent text-slate-500 hover:text-slate-700'
          }`}
        >
          <History className="w-4 h-4" />
          Historique Sorties ({sorties.length})
        </button>
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-red-50 border border-red-200 text-red-700 text-xs flex justify-between">
          <span>{error}</span>
          <button onClick={fetchAll} className="underline font-bold">Réessayer</button>
        </div>
      )}

      {/* TAB 1: PALETTES */}
      {activeTab === 'palettes' && (
        <>
          <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm flex flex-col sm:flex-row items-center justify-between gap-4">
            <div className="relative w-full sm:w-96">
              <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-3" />
              <input
                type="text"
                placeholder="Rechercher palette, article, N° BR, fournisseur..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                className="w-full pl-10 pr-4 py-2 border border-slate-200 rounded-xl text-xs sm:text-sm focus:outline-none focus:ring-2 focus:ring-[#2563EB]/20 focus:border-[#2563EB]"
              />
            </div>
            <select
              value={selectedEmplacement}
              onChange={(e) => setSelectedEmplacement(e.target.value)}
              className="px-3 py-2 border border-slate-200 rounded-xl text-xs bg-slate-50 font-medium text-slate-700"
            >
              <option value="">Tous les emplacements</option>
              {emplacements.map(emp => <option key={emp} value={emp}>{emp}</option>)}
            </select>
          </div>

          <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse text-xs">
                <thead>
                  <tr className="bg-slate-50 border-b border-slate-200 text-slate-600 font-bold uppercase text-[11px]">
                    <th className="py-3 px-4">Palette (QR)</th>
                    <th className="py-3 px-4">Contenu (Articles / Lots / Emballage)</th>
                    <th className="py-3 px-4">Emplacement</th>
                    <th className="py-3 px-4">Réception</th>
                    <th className="py-3 px-4 text-center">Statut</th>
                    <th className="py-3 px-4 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {palettes.length === 0 ? (
                    <tr><td colSpan={6} className="py-10 text-center text-slate-400">Aucune palette disponible.</td></tr>
                  ) : palPag.pagedItems.map((p) => {
                    const activeLines = (p.lignes || []).filter(l => Number(l.qte_restante_base) > 0);
                    return (
                      <tr key={p.id} className="hover:bg-blue-50/30 transition-colors">
                        <td className="py-3.5 px-4 font-mono font-bold text-[#2563EB] align-top whitespace-nowrap">
                          <div className="flex items-center gap-1.5">
                            <QrCode className="w-3.5 h-3.5" />
                            <span>{p.code_palette}</span>
                          </div>
                          <div className="text-[10px] font-sans font-normal text-slate-400 mt-0.5 flex items-center gap-1">
                            <Clock className="w-2.5 h-2.5" />
                            {p.jours_en_magasin || 0} j en stock
                          </div>
                        </td>
                        <td className="py-3.5 px-4">
                          {activeLines.length > 0 ? (
                            <div className="space-y-1.5">
                              {activeLines.map(line => (
                                <div key={line.id} className="flex flex-wrap items-center gap-2 bg-slate-50 px-2.5 py-1.5 rounded-lg border border-slate-200/70">
                                  <span className="font-bold text-slate-800">{line.article_code}</span>
                                  <span className="text-[11px] font-mono bg-white px-1.5 py-0.5 rounded border border-slate-200 text-slate-600">
                                    Lot: {line.lot_fournisseur}
                                  </span>
                                  <span className="text-[11px] font-semibold text-[#2563EB]">
                                    {formatPackagingSummary(line)}
                                  </span>
                                  <span className="text-[10px] px-1.5 py-0.5 rounded-full bg-emerald-50 text-emerald-700 border border-emerald-200 font-semibold">
                                    {line.atelier_autorise || 'TOUS'}
                                  </span>
                                </div>
                              ))}
                            </div>
                          ) : (
                            <div>
                              <span className="font-bold text-slate-800">{p.article_code}</span>
                              <span className="ml-2 text-slate-500">{p.quantite} pce</span>
                            </div>
                          )}
                        </td>
                        <td className="py-3.5 px-4 align-top whitespace-nowrap">
                          <div className="flex items-center gap-1.5">
                            <span className="inline-flex items-center gap-1 px-2 py-1 rounded bg-slate-100 text-slate-700 font-medium">
                              <MapPin className="w-3 h-3" />
                              {p.emplacement || 'Zone Magasin'}
                            </span>
                            <button
                              onClick={() => { setEditingPalette(p); setNewEmplacement(p.emplacement || ''); }}
                              className="p-1 text-slate-400 hover:text-[#2563EB]"
                              title="Modifier emplacement"
                            >
                              <Edit2 className="w-3 h-3" />
                            </button>
                          </div>
                        </td>
                        <td className="py-3.5 px-4 align-top whitespace-nowrap">
                          <span className="px-2 py-0.5 rounded bg-blue-50 text-[#2563EB] font-mono text-[11px]">
                            {p.numero_reception}
                          </span>
                          <div className="text-[11px] text-slate-500 mt-1">{p.fournisseur}</div>
                        </td>
                        <td className="py-3.5 px-4 align-top text-center">
                          <span className={`px-2.5 py-0.5 rounded-full text-[11px] font-bold ${
                            p.statut === 'PARTIELLE'
                              ? 'bg-amber-50 text-amber-700 border border-amber-200'
                              : 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                          }`}>
                            {p.statut}
                          </span>
                        </td>
                        <td className="py-3.5 px-4 align-top text-right">
                          <button
                            onClick={() => openSortieModal(p)}
                            className="inline-flex items-center gap-1 px-3 py-1.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white rounded-lg text-xs font-semibold shadow-sm transition"
                          >
                            <ArrowUpRight className="w-3.5 h-3.5" />
                            Sortie Atelier
                          </button>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
            <Pagination page={palPag.page} totalPages={palPag.totalPages} totalItems={palPag.totalItems} pageSize={palPag.pageSize} onPageChange={palPag.setPage} />
          </div>
        </>
      )}

      {/* TAB 2: OF */}
      {activeTab === 'of' && (
        <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
          <table className="w-full text-left text-xs">
            <thead className="bg-slate-50 border-b border-slate-200 text-slate-600 font-bold uppercase text-[11px]">
              <tr>
                <th className="py-3 px-4">N° OF (SAP)</th>
                <th className="py-3 px-4">Atelier</th>
                <th className="py-3 px-4 text-right">Quantité Cible</th>
                <th className="py-3 px-4 text-right">Déjà Lancé (Sorties)</th>
                <th className="py-3 px-4 text-center">Statut</th>
                <th className="py-3 px-4 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {ofs.length === 0 ? (
                <tr><td colSpan={6} className="py-10 text-center text-slate-400">Aucun OF enregistré.</td></tr>
              ) : ofPag.pagedItems.map(o => (
                <tr key={o.id} className="hover:bg-slate-50">
                  <td className="py-3 px-4 font-mono font-bold text-[#2563EB]">{o.numero_of}</td>
                  <td className="py-3 px-4 font-semibold text-slate-700">{o.atelier}</td>
                  <td className="py-3 px-4 text-right font-bold">{Number(o.quantite_of).toLocaleString('fr-FR')} {o.unite}</td>
                  <td className="py-3 px-4 text-right text-emerald-700 font-bold">
                    {Number(o.qte_sortie_totale || 0).toLocaleString('fr-FR')} {o.unite} ({o.nb_sorties || 0} sortie(s))
                  </td>
                  <td className="py-3 px-4 text-center">
                    <span className={`px-2.5 py-0.5 rounded-full text-[11px] font-bold ${
                      o.statut === 'EN_COURS' ? 'bg-blue-50 text-[#2563EB]' : 'bg-slate-100 text-slate-600'
                    }`}>{o.statut}</span>
                  </td>
                  <td className="py-3 px-4 text-right">
                    {o.statut === 'EN_COURS' && (
                      <button
                        onClick={async () => { await api.updateOrdreFabricationStatut(o.id, 'CLOTURE'); fetchAll(); }}
                        className="px-2.5 py-1 border border-slate-200 rounded text-[11px] hover:bg-slate-100"
                      >
                        Clôturer
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <Pagination page={ofPag.page} totalPages={ofPag.totalPages} totalItems={ofPag.totalItems} pageSize={ofPag.pageSize} onPageChange={ofPag.setPage} />
        </div>
      )}

      {/* TAB 3: SORTIES HISTORY */}
      {activeTab === 'history' && (
        <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
          <table className="w-full text-left text-xs">
            <thead className="bg-slate-50 border-b border-slate-200 text-slate-600 font-bold uppercase text-[11px]">
              <tr>
                <th className="py-3 px-4">Date</th>
                <th className="py-3 px-4">N° OF</th>
                <th className="py-3 px-4">Atelier</th>
                <th className="py-3 px-4">Palette</th>
                <th className="py-3 px-4">Article & Lot</th>
                <th className="py-3 px-4 text-right">Quantité Sortie</th>
                <th className="py-3 px-4">Opérateur</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {sorties.length === 0 ? (
                <tr><td colSpan={7} className="py-10 text-center text-slate-400">Aucune sortie enregistrée.</td></tr>
              ) : sorPag.pagedItems.map(s => (
                <tr key={s.id} className="hover:bg-slate-50">
                  <td className="py-3 px-4 text-slate-500">{new Date(s.date_sortie).toLocaleString('fr-FR')}</td>
                  <td className="py-3 px-4 font-mono font-bold text-[#2563EB]">{s.numero_of || '-'}</td>
                  <td className="py-3 px-4 font-semibold">{s.atelier_destination}</td>
                  <td className="py-3 px-4 font-mono">{s.code_palette || `#${s.palette_id}`}</td>
                  <td className="py-3 px-4">
                    <span className="font-bold">{s.article_code}</span>
                    <span className="ml-2 text-[11px] font-mono text-slate-500">Lot: {s.lot_fournisseur}</span>
                  </td>
                  <td className="py-3 px-4 text-right font-bold text-red-600">
                    -{Number(s.qte_base_sortie).toLocaleString('fr-FR')} {s.unite_base}
                  </td>
                  <td className="py-3 px-4 text-slate-600">{s.operateur}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <Pagination page={sorPag.page} totalPages={sorPag.totalPages} totalItems={sorPag.totalItems} pageSize={sorPag.pageSize} onPageChange={sorPag.setPage} />
        </div>
      )}

      {/* SORTIE MODAL */}
      {sortiePalette && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/45 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-md overflow-hidden">
            <div className="px-6 py-4 bg-[#2563EB] text-white flex items-center justify-between">
              <h3 className="font-bold text-sm flex items-center gap-2">
                <ArrowUpRight className="w-4 h-4" />
                Sortie Atelier — {sortiePalette.code_palette}
              </h3>
              <button onClick={() => setSortiePalette(null)}><X className="w-5 h-5" /></button>
            </div>
            <form onSubmit={handleConfirmSortie} className="p-6 space-y-4 text-xs">
              {sortieError && (
                <div className="p-3 bg-red-50 border border-red-200 text-red-700 rounded-lg flex items-start gap-2 font-semibold">
                  <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{sortieError}</span>
                </div>
              )}

              <div>
                <label className="block font-bold text-slate-700 mb-1">Ordre de Fabrication (OF)</label>
                <select
                  value={selectedOfId}
                  onChange={(e) => {
                    setSelectedOfId(e.target.value);
                    const found = ofs.find(o => String(o.id) === e.target.value);
                    if (found) setSortieAtelier(found.atelier);
                  }}
                  className="w-full px-3 py-2 border border-slate-200 rounded-lg"
                >
                  <option value="">-- Sans OF / Sortie directe --</option>
                  {ofs.filter(o => o.statut === 'EN_COURS').map(o => (
                    <option key={o.id} value={o.id}>{o.numero_of} ({o.atelier} • {o.quantite_of} {o.unite})</option>
                  ))}
                </select>
              </div>

              <div>
                <label className="block font-bold text-slate-700 mb-1">Atelier de Destination</label>
                <select
                  value={sortieAtelier}
                  onChange={(e) => setSortieAtelier(e.target.value)}
                  className="w-full px-3 py-2 border border-slate-200 rounded-lg"
                >
                  <option value="Injection">Atelier Injection</option>
                  <option value="Montage">Atelier Montage</option>
                  <option value="Étalonnage">Atelier Étalonnage</option>
                </select>
              </div>

              <div>
                <label className="block font-bold text-slate-700 mb-1">Mode de Sortie</label>
                <div className="grid grid-cols-3 gap-2">
                  {(['PALETTE', 'EMBALLAGE', 'UNITE_BASE'] as const).map(m => (
                    <button
                      type="button"
                      key={m}
                      onClick={() => setSortieMode(m)}
                      className={`py-2 px-2 rounded-lg border font-bold text-[11px] ${
                        sortieMode === m ? 'bg-[#2563EB] text-white border-[#2563EB]' : 'bg-slate-50 text-slate-700 border-slate-200'
                      }`}
                    >
                      {m === 'PALETTE' ? 'Toute Palette' : m === 'EMBALLAGE' ? 'Carton / Sac' : 'À l’unité'}
                    </button>
                  ))}
                </div>
              </div>

              {sortieMode !== 'PALETTE' && (
                <>
                  <div>
                    <label className="block font-bold text-slate-700 mb-1">Article / Lot sur la palette</label>
                    <select
                      value={selectedLigneId}
                      onChange={(e) => setSelectedLigneId(Number(e.target.value))}
                      className="w-full px-3 py-2 border border-slate-200 rounded-lg"
                    >
                      {(sortiePalette.lignes || []).filter(l => Number(l.qte_restante_base) > 0).map(l => (
                        <option key={l.id} value={l.id}>
                          {l.article_code} — Lot {l.lot_fournisseur} ({formatPackagingSummary(l)})
                        </option>
                      ))}
                    </select>
                  </div>

                  <div>
                    <label className="block font-bold text-slate-700 mb-1">
                      Quantité ({sortieMode === 'EMBALLAGE' ? (selectedLineObj?.type_emballage || 'Emballages') : (selectedLineObj?.unite_base || 'pce')})
                    </label>
                    <input
                      type="number"
                      step="0.001"
                      min="0.001"
                      required
                      value={sortieQty}
                      onChange={(e) => setSortieQty(e.target.value)}
                      className="w-full px-3 py-2 border border-slate-200 rounded-lg font-bold text-sm"
                    />
                    {sortieMode === 'EMBALLAGE' && selectedLineObj && (
                      <div className="text-[11px] text-[#2563EB] font-semibold mt-1">
                        = {(Number(sortieQty || 0) * Number(selectedLineObj.contenance_unitaire || 1)).toLocaleString('fr-FR')} {selectedLineObj.unite_base}
                      </div>
                    )}
                  </div>
                </>
              )}

              <div className="pt-3 border-t flex justify-end gap-2">
                <button type="button" onClick={() => setSortiePalette(null)} className="px-4 py-2 border rounded-lg">Annuler</button>
                <button
                  type="submit"
                  disabled={submittingSortie}
                  className="px-5 py-2 bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg font-bold flex items-center gap-1.5"
                >
                  <CheckCircle2 className="w-4 h-4" />
                  {submittingSortie ? 'Validation...' : 'Confirmer Sortie'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* CREATE OF MODAL */}
      {showOfModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/45 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-sm overflow-hidden">
            <div className="px-6 py-4 bg-[#2563EB] text-white flex items-center justify-between">
              <h3 className="font-bold text-sm">Nouvel OF (depuis SAP)</h3>
              <button onClick={() => setShowOfModal(false)}><X className="w-5 h-5" /></button>
            </div>
            <form onSubmit={handleCreateOf} className="p-6 space-y-4 text-xs">
              <div>
                <label className="block font-bold text-slate-700 mb-1">N° OF *</label>
                <input
                  type="text"
                  required
                  placeholder="Ex: OF-2026-118"
                  value={newOfNum}
                  onChange={(e) => setNewOfNum(e.target.value)}
                  className="w-full px-3 py-2 border border-slate-200 rounded-lg font-mono"
                />
              </div>
              <div>
                <label className="block font-bold text-slate-700 mb-1">Atelier *</label>
                <select
                  value={newOfAtelier}
                  onChange={(e) => setNewOfAtelier(e.target.value)}
                  className="w-full px-3 py-2 border border-slate-200 rounded-lg"
                >
                  <option value="Injection">Atelier Injection</option>
                  <option value="Montage">Atelier Montage</option>
                  <option value="Étalonnage">Atelier Étalonnage</option>
                </select>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block font-bold text-slate-700 mb-1">Quantité OF *</label>
                  <input
                    type="number"
                    step="0.001"
                    required
                    value={newOfQty}
                    onChange={(e) => setNewOfQty(e.target.value)}
                    className="w-full px-3 py-2 border border-slate-200 rounded-lg"
                  />
                </div>
                <div>
                  <label className="block font-bold text-slate-700 mb-1">Unité</label>
                  <select
                    value={newOfUnite}
                    onChange={(e) => setNewOfUnite(e.target.value)}
                    className="w-full px-3 py-2 border border-slate-200 rounded-lg"
                  >
                    <option value="pce">pce</option>
                    <option value="kg">kg</option>
                  </select>
                </div>
              </div>
              <div className="pt-3 border-t flex justify-end gap-2">
                <button type="button" onClick={() => setShowOfModal(false)} className="px-4 py-2 border rounded-lg">Annuler</button>
                <button type="submit" disabled={savingOf} className="px-5 py-2 bg-[#2563EB] text-white rounded-lg font-bold">
                  {savingOf ? 'Création...' : 'Créer OF'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* EDIT LOCATION MODAL */}
      {editingPalette && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/45 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-sm p-6 space-y-4 text-xs">
            <h3 className="font-bold text-sm text-slate-800">Emplacement — {editingPalette.code_palette}</h3>
            <input
              type="text"
              value={newEmplacement}
              onChange={(e) => setNewEmplacement(e.target.value)}
              className="w-full px-3 py-2 border border-slate-200 rounded-lg"
              placeholder="Ex: Zone Magasin, Allée A..."
            />
            <div className="flex justify-end gap-2">
              <button onClick={() => setEditingPalette(null)} className="px-4 py-2 border rounded-lg">Annuler</button>
              <button onClick={handleSaveEmplacement} disabled={savingLocation} className="px-4 py-2 bg-[#2563EB] text-white rounded-lg font-bold">
                Enregistrer
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
