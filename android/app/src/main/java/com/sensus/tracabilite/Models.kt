package com.sensus.tracabilite

data class User(
    val id: Int,
    val username: String,
    val fullName: String,
    val role: String
)

data class BonLigne(
    val id: Int,
    val ligneNumero: Int,
    val codeArticle: String,
    val designationArticle: String,
    val numeroCommande: String,
    val quantiteAttendue: Double,
    val uniteMesure: String,
    val statutTechnique: String,
    val remarquesTechnique: String,
    val defautsTrouves: Int,
    val quantiteRecueMagasin: Double?,
    val statutMagasin: String,
    val remarquesMagasin: String,
    val emplacement: String
)

data class HistoriqueItem(
    val id: Int,
    val action: String,
    val details: String,
    val effectueParNom: String,
    val roleUtilisateur: String,
    val timestamp: String
)

data class BonReception(
    val id: Int,
    val numeroReception: String,
    val fournisseur: String,
    val dateReception: String,
    val statut: String,
    val creeParNom: String = "",
    val remarquesAppro: String = "",
    val decisionTechnique: String = "",
    val remarquesTechnique: String = "",
    val decisionMagasin: String = "",
    val remarquesMagasin: String = "",
    val totalLignes: Int = 0,
    val quantiteTotale: Double = 0.0,
    val totalDefauts: Int = 0,
    val firstArticleCode: String = "",
    val firstArticleName: String = "",
    val lignes: List<BonLigne> = emptyList(),
    val historique: List<HistoriqueItem> = emptyList()
)

data class CaisseItem(
    val id: Int,
    val codeCaisse: String,
    val articleCode: String,
    val numeroLotFournisseur: String,
    val quantite: Double,
    val dateScan: String,
    val scannePar: String
)

data class LotSummary(
    val lot: String,
    val nombreCaisses: Int,
    val quantiteTotale: Double
)

data class CaissesState(
    val totalCaisses: Int = 0,
    val totalPieces: Double = 0.0,
    val lots: List<LotSummary> = emptyList(),
    val caisses: List<CaisseItem> = emptyList()
)

data class PaletteItem(
    val id: Int,
    val codePalette: String,
    val numeroReception: String,
    val articleCode: String,
    val designation: String,
    val fournisseur: String,
    val quantite: Double,
    val emplacement: String,
    val statut: String
)

data class DashboardStats(
    val totalBons: Int = 0,
    val totalArticles: Int = 0,
    val enAttenteTechnique: Int = 0,
    val enAttenteMagasin: Int = 0,
    val valideMagasin: Int = 0,
    val nonConforme: Int = 0,
    val dureeMoyenneJours: Double = 0.0
)

data class NotificationItem(
    val id: Int,
    val titre: String,
    val message: String,
    val bonReceptionId: Int?,
    val lu: Boolean,
    val dateCreation: String
)

data class ArticleItem(
    val id: Int,
    val code: String,
    val name: String,
    val uniteMesure: String
)

data class FournisseurItem(
    val id: Int,
    val code: String,
    val name: String
)

data class CommandeItem(
    val id: Int,
    val numeroCommande: String,
    val fournisseurNom: String,
    val dateCommande: String,
    val statut: String,
    val totalLignes: Int,
    val quantiteTotale: Double
)
