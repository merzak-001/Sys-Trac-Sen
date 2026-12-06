package com.sensus.tracabilite

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

val SensusBlue = Color(0xFF2563EB)
val SensusBlueDark = Color(0xFF0F172A)
val SensusGreen = Color(0xFF10B981)

@Composable
fun StatusPill(statut: String) {
    val (label, bg, fg) = when (statut) {
        "EN_ATTENTE_TECHNIQUE" -> Triple("Attente Contrôle Tech", Color(0xFFFDE047), Color(0xFF422006))
        "EN_COURS_TECHNIQUE" -> Triple("En cours Contrôle Tech", Color(0xFF9333EA), Color.White)
        "VALIDE_TECHNIQUE" -> Triple("Attente Magasin", Color(0xFF2563EB), Color.White)
        "VALIDE_MAGASIN" -> Triple("Validé (Clôturé)", Color(0xFF059669), Color.White)
        "NON_CONFORME" -> Triple("Non Conforme", Color(0xFFDC2626), Color.White)
        "ECART_MAGASIN" -> Triple("Clôturé avec Écart", Color(0xFFF97316), Color.White)
        else -> Triple(statut, Color(0xFF475569), Color.White)
    }

    Surface(color = bg, shape = RoundedCornerShape(50), shadowElevation = 1.dp) {
        Text(
            text = label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun LoginScreen(
    initialUrl: String,
    onLoginSuccess: (User, String) -> Unit
) {
    var serverUrl by remember { mutableStateOf(initialUrl) }
    var username by remember { mutableStateOf("magasin") }
    var password by remember { mutableStateOf("mag123") }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SensusBlue)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SensusBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = SensusGreen)
                    }
                    Column {
                        Text("SystemTracabilie", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = SensusBlue)
                        Text("Sensus International • Mobile", fontSize = 12.sp, color = Color(0xFF64748B))
                    }
                }

                // Quick Profile Selector (mirrors web LoginPage)
                Text("Profil Démo Rapide :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple("Appro", "appro", "appro123"),
                        Triple("Tech", "technique", "tech123"),
                        Triple("Magasin", "magasin", "mag123"),
                        Triple("Admin", "admin", "admin123")
                    ).forEach { (label, u, p) ->
                        AssistChip(
                            onClick = { username = u; password = p },
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }

                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("URL Serveur") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Identifiant") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Mot de passe") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg != null) {
                    Text(errorMsg!!, color = Color(0xFFDC2626), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            errorMsg = null
                            try {
                                ApiClient.baseUrl = serverUrl
                                val user = ApiClient.login(username, password)
                                onLoginSuccess(user, serverUrl)
                            } catch (e: Exception) {
                                errorMsg = e.message ?: "Erreur de connexion"
                            } finally {
                                loading = false
                            }
                        }
                    },
                    enabled = !loading && username.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = SensusBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Se Connecter", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShellScreen(
    user: User,
    onOpenDetail: (Int) -> Unit,
    onOpenScanner: (BonReception) -> Unit,
    onLogout: () -> Unit
) {
    var currentTab by remember { mutableStateOf("receptions") }
    var notifications by remember { mutableStateOf<List<NotificationItem>>(emptyList()) }
    var showNotifDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(user.role, refreshTrigger) {
        try {
            notifications = ApiClient.getNotifications(user.role)
        } catch (_: Exception) {
        }
    }

    val unreadCount = notifications.count { !it.lu }
    val tabTitle = when (currentTab) {
        "receptions" -> "Bons de Réception"
        "queue_tech" -> "File Technique"
        "queue_mag" -> "File Magasin"
        "palettes" -> "Disponible pour Sortie"
        "dashboard" -> "Tableau de Bord"
        "commandes" -> "Commandes"
        "articles" -> "Articles"
        "fournisseurs" -> "Fournisseurs"
        else -> "SystemTracabilie"
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = SensusBlue,
                modifier = Modifier.width(270.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("SystemTracabilie", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text("${user.fullName} (${user.role})", color = SensusGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.2f))
                Spacer(Modifier.height(8.dp))

                val navItems = buildList {
                    add(Triple("receptions", "Bons de Réception", Icons.Default.Inventory))
                    add(Triple("palettes", "Disponible pour Sortie", Icons.Default.Inventory2))
                    if (user.role == "technique" || user.role == "admin") {
                        add(Triple("queue_tech", "File Contrôle Tech", Icons.Default.Science))
                    }
                    if (user.role == "magasin" || user.role == "admin") {
                        add(Triple("queue_mag", "File Magasin", Icons.Default.Warehouse))
                    }
                    add(Triple("commandes", "Commandes", Icons.Default.ShoppingCart))
                    add(Triple("articles", "Articles", Icons.Default.Category))
                    add(Triple("fournisseurs", "Fournisseurs", Icons.Default.LocalShipping))
                    add(Triple("dashboard", "Tableau de Bord", Icons.Default.BarChart))
                }

                navItems.forEach { (key, label, icon) ->
                    NavigationDrawerItem(
                        selected = currentTab == key,
                        onClick = {
                            currentTab = key
                            scope.launch { drawerState.close() }
                        },
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(label, fontWeight = FontWeight.SemiBold) },
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = Color.White.copy(alpha = 0.18f),
                            selectedTextColor = Color.White,
                            selectedIconColor = SensusGreen,
                            unselectedContainerColor = Color.Transparent,
                            unselectedTextColor = Color(0xFFDBEAFE),
                            unselectedIconColor = Color(0xFF93C5FD)
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SensusBlue, titleContentColor = Color.White),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu", tint = Color.White)
                        }
                    },
                    title = { Text(tabTitle, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    actions = {
                        IconButton(onClick = { showNotifDialog = true }) {
                            BadgedBox(
                                badge = {
                                    if (unreadCount > 0) {
                                        Badge { Text("$unreadCount") }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Notifications, contentDescription = "Alertes", tint = Color.White)
                            }
                        }
                        IconButton(onClick = onLogout) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Déconnexion", tint = Color.White)
                        }
                    }
                )
            },
            floatingActionButton = {
                if ((user.role == "appro" || user.role == "admin") && currentTab == "receptions") {
                    FloatingActionButton(
                        onClick = { showCreateDialog = true },
                        containerColor = SensusBlue,
                        contentColor = Color.White
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Nouveau Bon")
                    }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    NavigationBarItem(
                        selected = currentTab == "receptions",
                        onClick = { currentTab = "receptions" },
                        icon = { Icon(Icons.Default.Inventory, contentDescription = null) },
                        label = { Text("Bons", fontSize = 11.sp) }
                    )
                    if (user.role == "magasin" || user.role == "admin") {
                        NavigationBarItem(
                            selected = currentTab == "queue_mag",
                            onClick = { currentTab = "queue_mag" },
                            icon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null) },
                            label = { Text("Magasin", fontSize = 11.sp) }
                        )
                    } else if (user.role == "technique") {
                        NavigationBarItem(
                            selected = currentTab == "queue_tech",
                            onClick = { currentTab = "queue_tech" },
                            icon = { Icon(Icons.Default.Science, contentDescription = null) },
                            label = { Text("Technique", fontSize = 11.sp) }
                        )
                    }
                    NavigationBarItem(
                        selected = currentTab == "palettes",
                        onClick = { currentTab = "palettes" },
                        icon = { Icon(Icons.Default.Inventory2, contentDescription = null) },
                        label = { Text("Palettes", fontSize = 11.sp) }
                    )
                    NavigationBarItem(
                        selected = currentTab == "sortie",
                        onClick = { currentTab = "sortie" },
                        icon = { Icon(Icons.Default.Outbox, contentDescription = null) },
                        label = { Text("Sortie OF", fontSize = 11.sp) }
                    )
                    NavigationBarItem(
                        selected = currentTab == "dashboard",
                        onClick = { currentTab = "dashboard" },
                        icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                        label = { Text("Stats", fontSize = 11.sp) }
                    )
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (currentTab) {
                    "receptions" -> ReceptionsListBody(
                        user = user,
                        forcedFilter = null,
                        refreshTrigger = refreshTrigger,
                        onOpenDetail = onOpenDetail,
                        onOpenScanner = onOpenScanner
                    )
                    "queue_tech" -> ReceptionsListBody(
                        user = user,
                        forcedFilter = "EN_ATTENTE_TECHNIQUE",
                        refreshTrigger = refreshTrigger,
                        onOpenDetail = onOpenDetail,
                        onOpenScanner = onOpenScanner
                    )
                    "queue_mag" -> ReceptionsListBody(
                        user = user,
                        forcedFilter = "VALIDE_TECHNIQUE",
                        refreshTrigger = refreshTrigger,
                        onOpenDetail = onOpenDetail,
                        onOpenScanner = onOpenScanner
                    )
                    "palettes" -> PalettesBody()
                    "sortie" -> SortieOfScreen(user = user)
                    "dashboard" -> DashboardTabView()
                    "commandes" -> CatalogTabsView("commandes")
                    "articles" -> CatalogTabsView("articles")
                    "fournisseurs" -> CatalogTabsView("fournisseurs")
                }
            }
        }
    }

    if (showNotifDialog) {
        AlertDialog(
            onDismissRequest = { showNotifDialog = false },
            title = { Text("Alertes (${unreadCount} non lues)", fontWeight = FontWeight.Bold) },
            text = {
                if (notifications.isEmpty()) {
                    Text("Aucune alerte pour le moment.", fontSize = 13.sp)
                } else {
                    LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(notifications.take(15), key = { it.id }) { n ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (n.lu) Color(0xFFF8FAFC) else Color(0xFFEFF6FF))
                                    .clickable {
                                        showNotifDialog = false
                                        n.bonReceptionId?.let { onOpenDetail(it) }
                                    }
                                    .padding(8.dp)
                            ) {
                                Text(n.titre, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = SensusBlue)
                                Text(n.message, fontSize = 11.sp, color = Color(0xFF334155))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            try { ApiClient.markAllNotificationsRead(user.role) } catch (_: Exception) {}
                            refreshTrigger++
                            showNotifDialog = false
                        }
                    }
                ) { Text("Tout marquer lu") }
            },
            dismissButton = { TextButton(onClick = { showNotifDialog = false }) { Text("Fermer") } }
        )
    }

    if (showCreateDialog) {
        CreateReceptionDialog(
            user = user,
            onDismiss = { showCreateDialog = false },
            onCreated = {
                showCreateDialog = false
                refreshTrigger++
            }
        )
    }
}

@Composable
fun ReceptionsListBody(
    user: User,
    forcedFilter: String?,
    refreshTrigger: Int,
    onOpenDetail: (Int) -> Unit,
    onOpenScanner: (BonReception) -> Unit
) {
    var bons by remember { mutableStateOf<List<BonReception>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var selectedStatus by remember {
        mutableStateOf(
            forcedFilter ?: if (user.role == "magasin") "VALIDE_TECHNIQUE"
            else if (user.role == "technique") "EN_ATTENTE_TECHNIQUE"
            else "TOUS"
        )
    }
    var search by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val effectiveStatus = forcedFilter ?: selectedStatus

    fun load() {
        scope.launch {
            loading = true
            errorMsg = null
            try {
                bons = ApiClient.getReceptions(effectiveStatus, search)
            } catch (e: Exception) {
                errorMsg = e.message
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(effectiveStatus, refreshTrigger) { load() }

    Column(Modifier.fillMaxSize().background(Color(0xFFF8FAFC))) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it; load() },
                placeholder = { Text("Rechercher N° bon, fournisseur...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { load() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Actualiser", tint = SensusBlue)
            }
        }

        if (forcedFilter == null) {
            val filters = listOf(
                "TOUS" to "Tous",
                "VALIDE_TECHNIQUE" to "Attente Magasin",
                "EN_ATTENTE_TECHNIQUE" to "Attente Tech",
                "VALIDE_MAGASIN" to "Validés",
                "NON_CONFORME" to "Non Conforme"
            )
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filters.forEach { (key, label) ->
                    FilterChip(
                        selected = selectedStatus == key,
                        onClick = { selectedStatus = key },
                        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }
        }

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = SensusBlue)
            }
        } else if (errorMsg != null) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(errorMsg!!, color = Color(0xFFDC2626), fontSize = 13.sp)
                    Button(onClick = { load() }) { Text("Réessayer") }
                }
            }
        } else if (bons.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Aucun bon trouvé pour ce filtre.", color = Color(0xFF64748B), fontSize = 13.sp)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(bons, key = { it.id }) { bon ->
                    val canScan = (user.role == "magasin" || user.role == "admin") && bon.statut == "VALIDE_TECHNIQUE"
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth().clickable { onOpenDetail(bon.id) }
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(bon.numeroReception, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = SensusBlue, fontSize = 14.sp)
                                StatusPill(bon.statut)
                            }
                            Text(bon.fournisseur, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color(0xFF0F172A))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${bon.totalLignes} art. • ${bon.firstArticleCode.ifBlank { "Article" }}", fontSize = 12.sp, color = Color(0xFF64748B))
                                Text("Qté: ${bon.quantiteTotale.toInt()}", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (canScan) {
                                    Button(
                                        onClick = { onOpenScanner(bon) },
                                        colors = ButtonDefaults.buttonColors(containerColor = SensusBlue),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = SensusGreen, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Scanner", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onOpenDetail(bon.id) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Détails / Actions", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PalettesBody() {
    var palettes by remember { mutableStateOf<List<PaletteItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var search by remember { mutableStateOf("") }
    var editingPalette by remember { mutableStateOf<PaletteItem?>(null) }
    val scope = rememberCoroutineScope()

    fun load() {
        scope.launch {
            loading = true
            try { palettes = ApiClient.getPalettesDisponibles(search) } catch (_: Exception) {} finally { loading = false }
        }
    }

    LaunchedEffect(Unit) { load() }

    Column(Modifier.fillMaxSize().background(Color(0xFFF8FAFC))) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it; load() },
            placeholder = { Text("Rechercher palette, article, zone...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        )
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SensusBlue) }
        } else {
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(palettes, key = { it.id }) { p ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().clickable { editingPalette = p }
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(p.codePalette, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = SensusBlue)
                                Text("${p.quantite.toInt()} pcs", fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                            }
                            Text("${p.articleCode} — ${p.designation}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("Bon: ${p.numeroReception} • Zone: ${p.emplacement}", fontSize = 11.sp, color = Color(0xFF64748B))
                        }
                    }
                }
            }
        }
    }

    if (editingPalette != null) {
        var newEmp by remember { mutableStateOf(editingPalette!!.emplacement) }
        AlertDialog(
            onDismissRequest = { editingPalette = null },
            title = { Text("Emplacement ${editingPalette!!.codePalette}", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(value = newEmp, onValueChange = { newEmp = it }, label = { Text("Zone / Rack") })
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            try {
                                ApiClient.updatePaletteEmplacement(editingPalette!!.id, newEmp.trim())
                                editingPalette = null
                                load()
                            } catch (_: Exception) {}
                        }
                    }
                ) { Text("Enregistrer") }
            },
            dismissButton = { TextButton(onClick = { editingPalette = null }) { Text("Annuler") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaisseScannerScreen(
    bon: BonReception,
    user: User,
    onBack: () -> Unit,
    onValidated: () -> Unit
) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(CaissesState()) }
    var loading by remember { mutableStateOf(true) }
    var manualInput by remember { mutableStateOf("") }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }
    var isErrorFeedback by remember { mutableStateOf(false) }
    var validating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val expectedPieces = if (bon.quantiteTotale > 0) bon.quantiteTotale.toInt() else 504
    val expectedCaisses = maxOf(1, (expectedPieces + 503) / 504)

    fun feedbackBeep(success: Boolean) {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 90)
            tone.startTone(
                if (success) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_NACK,
                if (success) 130 else 250
            )
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(if (success) 70 else 180, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: Exception) {
        }
    }

    fun loadCaisses() {
        scope.launch {
            loading = true
            try {
                state = ApiClient.getCaissesByReception(bon.id)
            } catch (e: Exception) {
                feedbackMsg = e.message
                isErrorFeedback = true
            } finally {
                loading = false
            }
        }
    }

    fun processQr(payload: String) {
        scope.launch {
            try {
                state = ApiClient.scanCaisse(bon.id, payload, user.fullName)
                feedbackBeep(true)
                feedbackMsg = "✓ Caisse enregistrée ($payload)"
                isErrorFeedback = false
            } catch (e: Exception) {
                feedbackBeep(false)
                feedbackMsg = "⚠ ${e.message ?: "Erreur scan"}"
                isErrorFeedback = true
            }
        }
    }

    LaunchedEffect(bon.id) { loadCaisses() }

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
                        Text("Scanner • ${bon.numeroReception}", fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(bon.fournisseur, fontSize = 11.sp, color = Color(0xFFBFDBFE))
                    }
                }
            )
        },
        bottomBar = {
            Surface(shadowElevation = 8.dp, color = Color.White) {
                Box(Modifier.fillMaxWidth().padding(12.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                validating = true
                                try {
                                    ApiClient.validerEntreeCaisses(bon.id, user.id, user.fullName)
                                    feedbackBeep(true)
                                    onValidated()
                                } catch (e: Exception) {
                                    feedbackBeep(false)
                                    feedbackMsg = e.message
                                    isErrorFeedback = true
                                } finally {
                                    validating = false
                                }
                            }
                        },
                        enabled = !validating && state.totalCaisses > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (validating) "Validation..." else "Valider l'Entrée Magasin (${state.totalCaisses} caisses)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(Color(0xFFF8FAFC)).padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { LiveBarcodeScannerBox(onCodeScanned = { code -> processQr(code) }) }

            if (feedbackMsg != null) {
                item {
                    Surface(
                        color = if (isErrorFeedback) Color(0xFFFEE2E2) else Color(0xFFD1FAE5),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = feedbackMsg!!,
                            color = if (isErrorFeedback) Color(0xFF991B1B) else Color(0xFF065F46),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            item {
                val progress = (state.totalCaisses.toFloat() / expectedCaisses.toFloat()).coerceIn(0f, 1f)
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Caisses: ${state.totalCaisses} / $expectedCaisses", fontWeight = FontWeight.Bold, color = SensusBlue, fontSize = 14.sp)
                            Text("${state.totalPieces.toInt()} / $expectedPieces pcs", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            color = if (progress >= 1f) SensusGreen else SensusBlue,
                            trackColor = Color(0xFFE2E8F0),
                            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))
                        )
                        if (state.lots.isNotEmpty()) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.lots.forEach { lot ->
                                    AssistChip(onClick = {}, label = { Text("${lot.lot}: ${lot.nombreCaisses} c. (${lot.quantiteTotale.toInt()} pcs)", fontSize = 11.sp) })
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = manualInput,
                        onValueChange = { manualInput = it },
                        placeholder = { Text("Code manuel: ART;LOT;QTE;CAISSE", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val code = manualInput.trim()
                            if (code.isNotEmpty()) {
                                manualInput = ""
                                processQr(code)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SensusBlue),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("OK", fontWeight = FontWeight.Bold) }
                }
            }

            item {
                Text("Caisses scannées (${state.caisses.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF334155))
            }

            if (loading) {
                item { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SensusBlue) } }
            } else {
                items(state.caisses.reversed(), key = { it.id }) { caisse ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(caisse.codeCaisse, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = SensusBlue)
                                Text("${caisse.articleCode} • Lot ${caisse.numeroLotFournisseur} • ${caisse.quantite.toInt()} pcs", fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        try { state = ApiClient.deleteCaisse(bon.id, caisse.id) } catch (_: Exception) {}
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = Color(0xFFDC2626))
                            }
                        }
                    }
                }
            }
        }
    }
}
