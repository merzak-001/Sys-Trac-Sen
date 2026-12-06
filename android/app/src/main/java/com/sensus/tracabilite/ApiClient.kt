package com.sensus.tracabilite

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object ApiClient {
    var baseUrl: String = "http://192.168.1.253:1000"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun cleanBase(): String = baseUrl.trim().trimEnd('/')

    private suspend fun requestRaw(
        method: String,
        path: String,
        body: JSONObject? = null
    ): String = withContext(Dispatchers.IO) {
        val reqBuilder = Request.Builder().url("${cleanBase()}$path")
        when (method) {
            "GET" -> reqBuilder.get()
            "DELETE" -> reqBuilder.delete()
            "POST" -> reqBuilder.post((body?.toString() ?: "{}").toRequestBody(jsonType))
            "PUT" -> reqBuilder.put((body?.toString() ?: "{}").toRequestBody(jsonType))
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty().trim()
            if (!resp.isSuccessful) {
                val errMsg = try {
                    val j = JSONObject(raw)
                    j.optString("error").ifBlank { j.optString("message") }
                } catch (_: Exception) {
                    ""
                }.ifBlank { "Erreur HTTP ${resp.code}" }
                throw Exception(errMsg)
            }
            if (raw.startsWith("{")) {
                val j = JSONObject(raw)
                if (j.has("success") && !j.optBoolean("success", true)) {
                    throw Exception(j.optString("error").ifBlank { "Erreur serveur" })
                }
            }
            raw
        }
    }

    private fun toJsonArray(raw: String, vararg keys: String): JSONArray {
        val t = raw.trim()
        if (t.startsWith("[")) return JSONArray(t)
        if (t.startsWith("{")) {
            val obj = JSONObject(t)
            for (k in keys) {
                obj.optJSONArray(k)?.let { return it }
            }
        }
        return JSONArray()
    }

    suspend fun login(username: String, password: String): User {
        val body = JSONObject()
            .put("username", username.trim())
            .put("password", password)
        val raw = requestRaw("POST", "/api/auth/login", body)
        val json = JSONObject(raw)
        val u = json.getJSONObject("user")
        return User(
            id = u.getInt("id"),
            username = u.optString("username"),
            fullName = u.optString("full_name", u.optString("username")),
            role = u.optString("role", "appro")
        )
    }

    suspend fun getReceptions(
        statut: String? = null,
        search: String? = null,
        filterTab: String? = null,
        userRole: String? = null
    ): List<BonReception> {
        val params = mutableListOf<String>()
        if (!statut.isNullOrBlank() && statut != "TOUS") {
            params.add("statut=${URLEncoder.encode(statut, "UTF-8")}")
        }
        if (!search.isNullOrBlank()) {
            params.add("search=${URLEncoder.encode(search.trim(), "UTF-8")}")
        }
        if (!filterTab.isNullOrBlank()) {
            params.add("filter_tab=${URLEncoder.encode(filterTab, "UTF-8")}")
        }
        if (!userRole.isNullOrBlank()) {
            params.add("user_role=${URLEncoder.encode(userRole, "UTF-8")}")
        }
        val qs = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
        val raw = requestRaw("GET", "/api/receptions$qs")
        val arr = toJsonArray(raw, "bons", "receptions", "data")
        val list = mutableListOf<BonReception>()
        for (i in 0 until arr.length()) {
            list.add(parseBonSummary(arr.getJSONObject(i)))
        }
        return list
    }

    suspend fun getReceptionById(id: Int): BonReception {
        val raw = requestRaw("GET", "/api/receptions/$id")
        val o = JSONObject(raw)
        val bonObj = o.optJSONObject("bon") ?: o
        val base = parseBonSummary(bonObj)

        val lignesArr = o.optJSONArray("lignes") ?: bonObj.optJSONArray("lignes") ?: JSONArray()
        val lignes = mutableListOf<BonLigne>()
        for (i in 0 until lignesArr.length()) {
            val l = lignesArr.getJSONObject(i)
            lignes.add(
                BonLigne(
                    id = l.optInt("id", i),
                    ligneNumero = l.optInt("ligne_numero", i + 1),
                    codeArticle = l.optString("code_article"),
                    designationArticle = l.optString("designation_article"),
                    numeroCommande = l.optString("numero_commande"),
                    quantiteAttendue = l.optDouble("quantite_attendue", 0.0),
                    uniteMesure = l.optString("unite_mesure", "pce"),
                    statutTechnique = l.optString("statut_technique", "EN_ATTENTE"),
                    remarquesTechnique = l.optString("remarques_technique").ifBlank { l.optString("commentaire_technique") },
                    defautsTrouves = l.optInt("defauts_trouves", 0),
                    quantiteRecueMagasin = if (l.isNull("quantite_recue_magasin")) null else l.optDouble("quantite_recue_magasin"),
                    statutMagasin = l.optString("statut_magasin", "EN_ATTENTE"),
                    remarquesMagasin = l.optString("remarques_magasin"),
                    emplacement = l.optString("emplacement")
                )
            )
        }

        val histArr = o.optJSONArray("historique") ?: bonObj.optJSONArray("historique") ?: JSONArray()
        val hist = mutableListOf<HistoriqueItem>()
        for (i in 0 until histArr.length()) {
            val h = histArr.getJSONObject(i)
            hist.add(
                HistoriqueItem(
                    id = h.optInt("id", i),
                    action = h.optString("action"),
                    details = h.optString("details"),
                    effectueParNom = h.optString("user_nom").ifBlank { h.optString("effectue_par_nom", "Système") },
                    roleUtilisateur = h.optString("role_utilisateur"),
                    timestamp = h.optString("timestamp")
                )
            )
        }

        return base.copy(lignes = lignes, historique = hist)
    }

    suspend fun createReception(
        fournisseur: String,
        dateReception: String,
        remarquesAppro: String,
        userId: Int,
        userName: String,
        codeArticle: String,
        designationArticle: String,
        quantite: Double,
        unite: String
    ) {
        val items = JSONArray().put(
            JSONObject()
                .put("code_article", codeArticle)
                .put("designation_article", designationArticle)
                .put("quantite_attendue", quantite)
                .put("unite_mesure", unite)
        )
        val body = JSONObject()
            .put("fournisseur", fournisseur)
            .put("date_reception", dateReception)
            .put("remarques_appro", remarquesAppro)
            .put("cree_par_id", userId)
            .put("cree_par_nom", userName)
            .put("items", items)
        requestRaw("POST", "/api/receptions", body)
    }

    suspend fun updateReception(
        bonId: Int,
        fournisseur: String,
        remarquesAppro: String,
        user: User,
        statut: String? = null
    ) {
        val body = JSONObject()
            .put("fournisseur", fournisseur)
            .put("remarques_appro", remarquesAppro)
            .put("user_role", user.role)
            .put("user_id", user.id)
            .put("user_nom", user.fullName)
        if (!statut.isNullOrBlank()) {
            body.put("statut", statut)
        }
        requestRaw("PUT", "/api/receptions/$bonId", body)
    }

    suspend fun submitTechnique(
        bonId: Int,
        user: User,
        decision: String,
        remarques: String,
        lignes: List<BonLigne>
    ) {
        val lignesArr = JSONArray()
        lignes.forEach { l ->
            lignesArr.put(
                JSONObject()
                    .put("id", l.id)
                    .put("statut_technique", if (decision == "NON_CONFORME") "NON_CONFORME" else "CONFORME")
                    .put("defauts_trouves", l.defautsTrouves)
                    .put("remarques_technique", remarques)
            )
        }
        val body = JSONObject()
            .put("user_id", user.id)
            .put("user_nom", user.fullName)
            .put("decision_technique", decision)
            .put("remarques_technique", remarques)
            .put("lignes", lignesArr)
        requestRaw("POST", "/api/receptions/$bonId/technique", body)
    }

    suspend fun submitMagasin(
        bonId: Int,
        user: User,
        decision: String,
        remarques: String,
        lignes: List<BonLigne>
    ) {
        val lignesArr = JSONArray()
        lignes.forEach { l ->
            lignesArr.put(
                JSONObject()
                    .put("id", l.id)
                    .put("quantite_recue_magasin", l.quantiteRecueMagasin ?: l.quantiteAttendue)
                    .put("statut_magasin", if (decision == "CONFORME") "CONFORME" else "ECART")
                    .put("remarques_magasin", remarques)
                    .put("emplacement", l.emplacement.ifBlank { "Zone Magasin" })
            )
        }
        val body = JSONObject()
            .put("user_id", user.id)
            .put("user_nom", user.fullName)
            .put("decision_magasin", decision)
            .put("remarques_magasin", remarques)
            .put("lignes", lignesArr)
        requestRaw("POST", "/api/receptions/$bonId/magasin", body)
    }

    suspend fun getCaissesByReception(bonId: Int): CaissesState {
        val raw = requestRaw("GET", "/api/receptions/$bonId/caisses")
        return parseCaissesState(JSONObject(raw))
    }

    suspend fun scanCaisse(bonId: Int, qrPayload: String, scannePar: String): CaissesState {
        val body = JSONObject()
            .put("qr_payload", qrPayload)
            .put("scanne_par", scannePar)
        val raw = requestRaw("POST", "/api/receptions/$bonId/scan-caisse", body)
        return parseCaissesState(JSONObject(raw))
    }

    suspend fun deleteCaisse(bonId: Int, caisseId: Int): CaissesState {
        val raw = requestRaw("DELETE", "/api/receptions/$bonId/caisses/$caisseId")
        return parseCaissesState(JSONObject(raw))
    }

    suspend fun validerEntreeCaisses(bonId: Int, userId: Int, userNom: String) {
        val body = JSONObject()
            .put("user_id", userId)
            .put("user_nom", userNom)
        requestRaw("POST", "/api/receptions/$bonId/valider-caisses", body)
    }

    suspend fun getPalettesDisponibles(search: String? = null): List<PaletteItem> {
        val qs = if (!search.isNullOrBlank()) "?search=${URLEncoder.encode(search.trim(), "UTF-8")}" else ""
        val raw = requestRaw("GET", "/api/palettes/disponibles$qs")
        val arr = toJsonArray(raw, "palettes")
        val list = mutableListOf<PaletteItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(parsePaletteObj(o, i))
        }
        return list
    }

    private fun parsePaletteObj(o: JSONObject, fallbackIdx: Int = 0): PaletteItem {
        val lignesArr = o.optJSONArray("lignes")
        val lignes = mutableListOf<PaletteLigne>()
        if (lignesArr != null) {
            for (j in 0 until lignesArr.length()) {
                val lo = lignesArr.getJSONObject(j)
                lignes.add(
                    PaletteLigne(
                        id = lo.optInt("id", j),
                        paletteId = lo.optInt("palette_id", o.optInt("id", 0)),
                        articleCode = lo.optString("article_code"),
                        designation = lo.optString("designation"),
                        lotFournisseur = lo.optString("lot_fournisseur"),
                        lotSource = lo.optString("lot_source", "FOURNISSEUR"),
                        typeEmballage = lo.optString("type_emballage", "CARTON"),
                        contenanceUnitaire = lo.optDouble("contenance_unitaire", 1.0),
                        uniteBase = lo.optString("unite_base", "pce"),
                        qteInitialeBase = lo.optDouble("qte_initiale_base", 0.0),
                        qteRestanteBase = lo.optDouble("qte_restante_base", 0.0),
                        atelierAutorise = lo.optString("atelier_autorise", "")
                    )
                )
            }
        }
        return PaletteItem(
            id = o.optInt("id", fallbackIdx),
            codePalette = o.optString("code_palette"),
            numeroReception = o.optString("numero_reception"),
            articleCode = o.optString("article_code").ifBlank { o.optString("code_article") },
            designation = o.optString("designation").ifBlank { o.optString("designation_article") },
            fournisseur = o.optString("fournisseur"),
            quantite = o.optDouble("quantite", 0.0),
            emplacement = o.optString("emplacement", "Zone Magasin"),
            statut = o.optString("statut", "DISPONIBLE"),
            lignes = lignes
        )
    }

    suspend fun getPaletteByCode(code: String): PaletteItem {
        val enc = URLEncoder.encode(code.trim(), "UTF-8")
        val raw = requestRaw("GET", "/api/palettes/code/$enc")
        val obj = JSONObject(raw).getJSONObject("palette")
        return parsePaletteObj(obj)
    }

    suspend fun getSapSummary(bonId: Int): List<SapSummaryItem> {
        val raw = requestRaw("GET", "/api/receptions/$bonId/sap-summary")
        val arr = toJsonArray(raw, "summary")
        val list = mutableListOf<SapSummaryItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                SapSummaryItem(
                    codeArticle = o.optString("code_article"),
                    designationArticle = o.optString("designation_article"),
                    uniteMesure = o.optString("unite_mesure", "pce"),
                    quantiteAttendue = o.optDouble("quantite_attendue", 0.0),
                    quantiteVerifiee = o.optDouble("quantite_verifiee", 0.0),
                    ecart = o.optDouble("ecart", 0.0)
                )
            )
        }
        return list
    }

    suspend fun getOrdresFabrication(): List<OrdreFabrication> {
        val raw = requestRaw("GET", "/api/of")
        val arr = toJsonArray(raw, "ofs")
        val list = mutableListOf<OrdreFabrication>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                OrdreFabrication(
                    id = o.optInt("id", i),
                    numeroOf = o.optString("numero_of"),
                    atelier = o.optString("atelier"),
                    quantiteOf = o.optDouble("quantite_of", 0.0),
                    unite = o.optString("unite", "pce"),
                    statut = o.optString("statut", "EN_COURS"),
                    qteSortieTotale = o.optDouble("qte_sortie_totale", 0.0)
                )
            )
        }
        return list
    }

    suspend fun createOrdreFabrication(numeroOf: String, atelier: String, quantite: Double, unite: String, creePar: String): OrdreFabrication {
        val body = JSONObject()
            .put("numero_of", numeroOf)
            .put("atelier", atelier)
            .put("quantite_of", quantite)
            .put("unite", unite)
            .put("cree_par", creePar)
        val raw = requestRaw("POST", "/api/of", body)
        val o = JSONObject(raw).getJSONObject("of")
        return OrdreFabrication(
            id = o.optInt("id"),
            numeroOf = o.optString("numero_of"),
            atelier = o.optString("atelier"),
            quantiteOf = o.optDouble("quantite_of", 0.0),
            unite = o.optString("unite", "pce"),
            statut = o.optString("statut", "EN_COURS"),
            qteSortieTotale = 0.0
        )
    }

    suspend fun createSortie(
        ofId: Int?,
        numeroOf: String?,
        atelierDestination: String,
        paletteId: Int,
        paletteLigneId: Int,
        modeSortie: String,
        quantite: Double?,
        operateur: String
    ) {
        val body = JSONObject()
            .put("of_id", ofId ?: JSONObject.NULL)
            .put("numero_of", numeroOf ?: JSONObject.NULL)
            .put("atelier_destination", atelierDestination)
            .put("palette_id", paletteId)
            .put("palette_ligne_id", paletteLigneId)
            .put("mode_sortie", modeSortie)
            .put("quantite", quantite ?: JSONObject.NULL)
            .put("operateur", operateur)
        requestRaw("POST", "/api/sorties", body)
    }

    suspend fun cancelTechnique(bonId: Int, user: User) {
        val body = JSONObject()
            .put("user_id", user.id)
            .put("user_nom", user.fullName)
            .put("role", user.role)
        requestRaw("POST", "/api/receptions/$bonId/cancel-technique", body)
    }

    suspend fun cancelMagasin(bonId: Int, user: User) {
        val body = JSONObject()
            .put("user_id", user.id)
            .put("user_nom", user.fullName)
            .put("role", user.role)
        requestRaw("POST", "/api/receptions/$bonId/cancel-magasin", body)
    }

    suspend fun updatePaletteEmplacement(paletteId: Int, emplacement: String) {
        val body = JSONObject().put("emplacement", emplacement)
        requestRaw("PUT", "/api/palettes/$paletteId", body)
    }

    suspend fun getStats(): DashboardStats {
        val raw = requestRaw("GET", "/api/stats")
        val o = JSONObject(raw)
        return DashboardStats(
            totalBons = o.optInt("total_bons", 0),
            totalArticles = o.optInt("total_articles", 0),
            enAttenteTechnique = o.optInt("en_attente_technique", 0),
            enAttenteMagasin = o.optInt("en_attente_magasin", 0),
            valideMagasin = o.optInt("valide_magasin", 0),
            nonConforme = o.optInt("non_conforme", 0),
            dureeMoyenneJours = o.optDouble("duree_moyenne_jours", 0.0)
        )
    }

    suspend fun getNotifications(role: String): List<NotificationItem> {
        val raw = requestRaw("GET", "/api/notifications?role=${URLEncoder.encode(role, "UTF-8")}")
        val arr = toJsonArray(raw, "notifications")
        val list = mutableListOf<NotificationItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                NotificationItem(
                    id = o.optInt("id", i),
                    titre = o.optString("titre"),
                    message = o.optString("message"),
                    bonReceptionId = if (o.isNull("bon_reception_id")) null else o.optInt("bon_reception_id"),
                    lu = o.optInt("lu", 0) != 0 || o.optBoolean("lu", false),
                    dateCreation = o.optString("date_creation")
                )
            )
        }
        return list
    }

    suspend fun markAllNotificationsRead(role: String) {
        requestRaw("POST", "/api/notifications/read-all", JSONObject().put("role", role))
    }

    suspend fun getArticles(search: String? = null): List<ArticleItem> {
        val qs = if (!search.isNullOrBlank()) "?search=${URLEncoder.encode(search.trim(), "UTF-8")}" else ""
        val raw = requestRaw("GET", "/api/articles$qs")
        val arr = toJsonArray(raw, "articles")
        val list = mutableListOf<ArticleItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                ArticleItem(
                    id = o.optInt("id", i),
                    code = o.optString("code"),
                    name = o.optString("name"),
                    uniteMesure = o.optString("unite_mesure", "pce")
                )
            )
        }
        return list
    }

    suspend fun getFournisseurs(search: String? = null): List<FournisseurItem> {
        val qs = if (!search.isNullOrBlank()) "?search=${URLEncoder.encode(search.trim(), "UTF-8")}" else ""
        val raw = requestRaw("GET", "/api/fournisseurs$qs")
        val arr = toJsonArray(raw, "fournisseurs")
        val list = mutableListOf<FournisseurItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                FournisseurItem(
                    id = o.optInt("id", i),
                    code = o.optString("code"),
                    name = o.optString("name")
                )
            )
        }
        return list
    }

    suspend fun getCommandes(search: String? = null): List<CommandeItem> {
        val qs = if (!search.isNullOrBlank()) "?search=${URLEncoder.encode(search.trim(), "UTF-8")}" else ""
        val raw = requestRaw("GET", "/api/commandes$qs")
        val arr = toJsonArray(raw, "commandes")
        val list = mutableListOf<CommandeItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                CommandeItem(
                    id = o.optInt("id", i),
                    numeroCommande = o.optString("numero_commande"),
                    fournisseurNom = o.optString("fournisseur_nom"),
                    dateCommande = o.optString("date_commande"),
                    statut = o.optString("statut"),
                    totalLignes = o.optInt("total_lignes", 0),
                    quantiteTotale = o.optDouble("quantite_totale", 0.0)
                )
            )
        }
        return list
    }

    private fun parseBonSummary(o: JSONObject): BonReception {
        val samples = o.optJSONArray("sample_items")
        val firstSample = if (samples != null && samples.length() > 0) samples.getJSONObject(0) else null
        return BonReception(
            id = o.getInt("id"),
            numeroReception = o.optString("numero_reception"),
            fournisseur = o.optString("fournisseur"),
            dateReception = o.optString("date_reception"),
            statut = o.optString("statut"),
            creeParNom = o.optString("cree_par_nom"),
            remarquesAppro = o.optString("remarques_appro"),
            decisionTechnique = o.optString("decision_technique"),
            remarquesTechnique = o.optString("remarques_technique"),
            decisionMagasin = o.optString("decision_magasin"),
            remarquesMagasin = o.optString("remarques_magasin"),
            totalLignes = o.optInt("total_lignes", 0),
            quantiteTotale = o.optDouble("quantite_totale", 0.0),
            totalDefauts = o.optInt("total_defauts", 0),
            firstArticleCode = firstSample?.optString("code_article").orEmpty(),
            firstArticleName = firstSample?.optString("designation_article").orEmpty()
        )
    }

    private fun parseCaissesState(json: JSONObject): CaissesState {
        val lotsArr = json.optJSONArray("lots") ?: JSONArray()
        val lots = mutableListOf<LotSummary>()
        for (i in 0 until lotsArr.length()) {
            val l = lotsArr.getJSONObject(i)
            lots.add(
                LotSummary(
                    lot = l.optString("lot"),
                    nombreCaisses = l.optInt("nombre_caisses", 0),
                    quantiteTotale = l.optDouble("quantite_totale", 0.0)
                )
            )
        }

        val caissesArr = json.optJSONArray("caisses") ?: JSONArray()
        val caisses = mutableListOf<CaisseItem>()
        for (i in 0 until caissesArr.length()) {
            val c = caissesArr.getJSONObject(i)
            caisses.add(
                CaisseItem(
                    id = c.getInt("id"),
                    codeCaisse = c.optString("code_caisse"),
                    articleCode = c.optString("article_code"),
                    numeroLotFournisseur = c.optString("numero_lot_fournisseur"),
                    quantite = c.optDouble("quantite", 0.0),
                    dateScan = c.optString("date_scan"),
                    scannePar = c.optString("scanne_par")
                )
            )
        }

        return CaissesState(
            totalCaisses = json.optInt("total_caisses", caisses.size),
            totalPieces = json.optDouble("total_pieces", 0.0),
            lots = lots,
            caisses = caisses
        )
    }
}
