package com.sensus.tracabilite

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BonDetailScreen(
    bonId: Int,
    user: User,
    onBack: () -> Unit,
    onOpenScanner: (BonReception) -> Unit,
    onChanged: () -> Unit
) {
    var bon by remember { mutableStateOf<BonReception?>(null) }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showTechDialog by remember { mutableStateOf(false) }
    var showMagDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun reload() {
        scope.launch {
            loading = true
            errorMsg = null
            try {
                bon = ApiClient.getReceptionById(bonId)
            } catch (e: Exception) {
                errorMsg = e.message
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(bonId) { reload() }

    val role = user.role
    val b = bon
    val canTech = b != null && (role == "technique" || role == "admin") &&
        (b.statut == "EN_ATTENTE_TECHNIQUE" || b.statut == "EN_COURS_TECHNIQUE")
    val canMag = b != null && (role == "magasin" || role == "admin") && b.statut == "VALIDE_TECHNIQUE"

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SensusBlue, titleContentColor = Color.White),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                title = {
                    Column {
                        Text(b?.numeroReception ?: "Détails Bon #$bonId", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        if (b != null) Text(b.fournisseur, fontSize = 11.sp, color = Color(0xFFBFDBFE))
                    }
                },
                actions = {
                    if (b != null) {
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Modifier", tint = Color.White)
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = SensusBlue)
            }
        } else if (errorMsg != null || b == null) {
            Box(Modifier.fillMaxSize().padding(padding).padding(20.dp), contentAlignment = Alignment.Center) {
                Text(errorMsg ?: "Bon introuvable", color = Color(0xFFDC2626))
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF8FAFC))
                    .padding(padding),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header card
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Statut Actuel", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF475569))
                                StatusPill(b.statut)
                            }
                            Text("Date réception : ${b.dateReception.take(10)}", fontSize = 12.sp, color = Color(0xFF475569))
                            if (b.remarquesAppro.isNotBlank()) {
                                Text("Appro : ${b.remarquesAppro}", fontSize = 12.sp, color = Color(0xFF1E293B))
                            }
                            if (b.decisionTechnique.isNotBlank()) {
                                Text("Technique (${b.decisionTechnique}) : ${b.remarquesTechnique}", fontSize = 12.sp, color = Color(0xFF7C2D12))
                            }
                            if (b.decisionMagasin.isNotBlank()) {
                                Text("Magasin (${b.decisionMagasin}) : ${b.remarquesMagasin}", fontSize = 12.sp, color = Color(0xFF065F46))
                            }
                        }
                    }
                }

                // Action buttons
                if (canTech || canMag) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (canTech) {
                                Button(
                                    onClick = { showTechDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(46.dp)
                                ) {
                                    Icon(Icons.Default.VerifiedUser, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Effectuer le Contrôle Technique", fontWeight = FontWeight.Bold)
                                }
                            }
                            if (canMag) {
                                Button(
                                    onClick = { onOpenScanner(b) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SensusBlue),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = SensusGreen)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Scanner Caisses (Caméra Live)", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { showMagDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(44.dp)
                                ) {
                                    Icon(Icons.Default.Warehouse, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Saisie Magasin Manuelle", fontWeight = FontWeight.Bold)
                                }
                            }
                            if ((user.role == "technique" || user.role == "admin") &&
                                (b.statut == "VALIDE_TECHNIQUE" || b.statut == "NON_CONFORME")
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            try {
                                                ApiClient.cancelTechnique(b.id, user)
                                                onChanged()
                                                reload()
                                            } catch (_: Exception) { }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                    modifier = Modifier.fillMaxWidth().height(44.dp)
                                ) {
                                    Text("Annuler Contrôle Technique", fontWeight = FontWeight.Bold)
                                }
                            }
                            if ((user.role == "magasin" || user.role == "admin") &&
                                (b.statut == "VALIDE_MAGASIN" || b.statut == "ECART_MAGASIN")
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            try {
                                                ApiClient.cancelMagasin(b.id, user)
                                                onChanged()
                                                reload()
                                            } catch (_: Exception) { }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                    modifier = Modifier.fillMaxWidth().height(44.dp)
                                ) {
                                    Text("Annuler Réception Magasin", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Lines
                item {
                    Text("Articles (${b.lignes.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1E293B))
                }
                items(b.lignes, key = { it.id }) { l ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(l.codeArticle, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = SensusBlue, fontSize = 13.sp)
                                Text("${l.quantiteAttendue.toInt()} ${l.uniteMesure}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Text(l.designationArticle, fontSize = 12.sp, color = Color(0xFF334155))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Tech: ${l.statutTechnique}", fontSize = 11.sp, color = Color(0xFF64748B))
                                Text("Magasin: ${l.quantiteRecueMagasin?.toInt() ?: "--"} (${l.statutMagasin})", fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                        }
                    }
                }

                // History
                item {
                    Text("Historique (${b.historique.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1E293B))
                }
                items(b.historique, key = { it.id }) { h ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(10.dp)) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(h.action, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = SensusBlue)
                            Text(h.details, fontSize = 12.sp, color = Color(0xFF1E293B))
                            Text("${h.effectueParNom} • ${h.timestamp.take(16).replace("T", " ")}", fontSize = 10.sp, color = Color(0xFF94A3B8))
                        }
                    }
                }
            }
        }
    }

    if (showTechDialog && b != null) {
        var decision by remember { mutableStateOf("CONFORME") }
        var remarques by remember { mutableStateOf("") }
        var saving by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showTechDialog = false },
            title = { Text("Contrôle Technique", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("CONFORME", "AVEC_RESERVE", "NON_CONFORME").forEach { opt ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { decision = opt }
                        ) {
                            RadioButton(selected = decision == opt, onClick = { decision = opt })
                            Text(opt, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    OutlinedTextField(
                        value = remarques,
                        onValueChange = { remarques = it },
                        label = { Text("Observations") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving,
                    onClick = {
                        scope.launch {
                            saving = true
                            try {
                                ApiClient.submitTechnique(b.id, user, decision, remarques, b.lignes)
                                showTechDialog = false
                                onChanged()
                                reload()
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) { Text("Valider") }
            },
            dismissButton = { TextButton(onClick = { showTechDialog = false }) { Text("Annuler") } }
        )
    }

    if (showMagDialog && b != null) {
        var decision by remember { mutableStateOf("CONFORME") }
        var remarques by remember { mutableStateOf("") }
        var saving by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showMagDialog = false },
            title = { Text("Réception Magasin", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("CONFORME", "AVEC_ECART").forEach { opt ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { decision = opt }
                        ) {
                            RadioButton(selected = decision == opt, onClick = { decision = opt })
                            Text(opt, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    OutlinedTextField(
                        value = remarques,
                        onValueChange = { remarques = it },
                        label = { Text("Remarques Magasin") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving,
                    onClick = {
                        scope.launch {
                            saving = true
                            try {
                                ApiClient.submitMagasin(b.id, user, decision, remarques, b.lignes)
                                showMagDialog = false
                                onChanged()
                                reload()
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) { Text("Clôturer") }
            },
            dismissButton = { TextButton(onClick = { showMagDialog = false }) { Text("Annuler") } }
        )
    }

    if (showEditDialog && b != null) {
        var fournisseur by remember { mutableStateOf(b.fournisseur) }
        var remarques by remember { mutableStateOf(b.remarquesAppro) }
        var saving by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Modifier ${b.numeroReception}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = fournisseur, onValueChange = { fournisseur = it }, label = { Text("Fournisseur") })
                    OutlinedTextField(value = remarques, onValueChange = { remarques = it }, label = { Text("Remarques Appro") })
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving,
                    onClick = {
                        scope.launch {
                            saving = true
                            try {
                                ApiClient.updateReception(b.id, fournisseur, remarques, user)
                                showEditDialog = false
                                onChanged()
                                reload()
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) { Text("Enregistrer") }
            },
            dismissButton = { TextButton(onClick = { showEditDialog = false }) { Text("Annuler") } }
        )
    }
}

@Composable
fun CreateReceptionDialog(
    user: User,
    onDismiss: () -> Unit,
    onCreated: () -> Unit
) {
    var fournisseur by remember { mutableStateOf("") }
    var codeArticle by remember { mutableStateOf("") }
    var designation by remember { mutableStateOf("") }
    var quantite by remember { mutableStateOf("504") }
    var remarques by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouveau Bon de Réception", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = fournisseur, onValueChange = { fournisseur = it }, label = { Text("Fournisseur") }, singleLine = true)
                OutlinedTextField(value = codeArticle, onValueChange = { codeArticle = it }, label = { Text("Code Article") }, singleLine = true)
                OutlinedTextField(value = designation, onValueChange = { designation = it }, label = { Text("Désignation") }, singleLine = true)
                OutlinedTextField(value = quantite, onValueChange = { quantite = it }, label = { Text("Quantité Attendue") }, singleLine = true)
                OutlinedTextField(value = remarques, onValueChange = { remarques = it }, label = { Text("Remarques") })
                if (err != null) Text(err!!, color = Color(0xFFDC2626), fontSize = 11.sp)
            }
        },
        confirmButton = {
            Button(
                enabled = !saving && fournisseur.isNotBlank() && codeArticle.isNotBlank(),
                onClick = {
                    scope.launch {
                        saving = true
                        err = null
                        try {
                            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                            ApiClient.createReception(
                                fournisseur = fournisseur.trim(),
                                dateReception = today,
                                remarquesAppro = remarques.trim(),
                                userId = user.id,
                                userName = user.fullName,
                                codeArticle = codeArticle.trim(),
                                designationArticle = designation.trim().ifBlank { codeArticle.trim() },
                                quantite = quantite.toDoubleOrNull() ?: 1.0,
                                unite = "pce"
                            )
                            onCreated()
                        } catch (e: Exception) {
                            err = e.message
                        } finally {
                            saving = false
                        }
                    }
                }
            ) { Text(if (saving) "Création..." else "Créer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
fun DashboardTabView() {
    var stats by remember { mutableStateOf<DashboardStats?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        try {
            stats = ApiClient.getStats()
        } catch (_: Exception) {
        } finally {
            loading = false
        }
    }

    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SensusBlue) }
    } else if (stats != null) {
        val s = stats!!
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(Color(0xFFF8FAFC)),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val cards = listOf(
                Triple("Total Bons de Réception", "${s.totalBons}", SensusBlue),
                Triple("En Attente Technique", "${s.enAttenteTechnique}", Color(0xFFD97706)),
                Triple("En Attente Magasin", "${s.enAttenteMagasin}", Color(0xFF2563EB)),
                Triple("Validés (Clôturés)", "${s.valideMagasin}", Color(0xFF059669)),
                Triple("Non Conformes", "${s.nonConforme}", Color(0xFFDC2626)),
                Triple("Total Articles Catalogue", "${s.totalArticles}", Color(0xFF7C3AED))
            )
            items(cards) { (title, value, color) ->
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color(0xFF334155))
                        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = color)
                    }
                }
            }
        }
    }
}

@Composable
fun CatalogTabsView(mode: String) {
    var search by remember { mutableStateOf("") }
    var articles by remember { mutableStateOf<List<ArticleItem>>(emptyList()) }
    var fournisseurs by remember { mutableStateOf<List<FournisseurItem>>(emptyList()) }
    var commandes by remember { mutableStateOf<List<CommandeItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    fun load() {
        scope.launch {
            loading = true
            try {
                when (mode) {
                    "articles" -> articles = ApiClient.getArticles(search)
                    "fournisseurs" -> fournisseurs = ApiClient.getFournisseurs(search)
                    "commandes" -> commandes = ApiClient.getCommandes(search)
                }
            } catch (_: Exception) {
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(mode) { load() }

    Column(Modifier.fillMaxSize().background(Color(0xFFF8FAFC))) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it; load() },
            placeholder = { Text("Rechercher...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        )
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SensusBlue) }
        } else {
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (mode) {
                    "articles" -> items(articles, key = { it.id }) { a ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(a.code, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = SensusBlue)
                                    Text(a.name, fontSize = 12.sp)
                                }
                                Text(a.uniteMesure, fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                        }
                    }
                    "fournisseurs" -> items(fournisseurs, key = { it.id }) { f ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(f.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(f.code, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = SensusBlue)
                            }
                        }
                    }
                    "commandes" -> items(commandes, key = { it.id }) { c ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(c.numeroCommande, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = SensusBlue)
                                    Text(c.statut, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(c.fournisseurNom, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
