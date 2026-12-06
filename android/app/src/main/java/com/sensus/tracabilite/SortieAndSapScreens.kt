package com.sensus.tracabilite

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import kotlin.math.floor

@Composable
fun SortieOfScreen(user: User) {
    val scope = rememberCoroutineScope()
    var ofs by remember { mutableStateOf<List<OrdreFabrication>>(emptyList()) }
    var selectedOf by remember { mutableStateOf<OrdreFabrication?>(null) }
    var selectedAtelier by remember { mutableStateOf("Montage") }
    var scannedCode by remember { mutableStateOf("") }
    var scannedPalette by remember { mutableStateOf<PaletteItem?>(null) }
    var selectedLigne by remember { mutableStateOf<PaletteLigne?>(null) }
    var sortieMode by remember { mutableStateOf("EMBALLAGE") }
    var qtyCount by remember { mutableStateOf(1) }
    var showScanner by remember { mutableStateOf(false) }
    var showCreateOf by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var successMsg by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            ofs = ApiClient.getOrdresFabrication().filter { it.statut == "EN_COURS" }
            if (ofs.isNotEmpty()) {
                selectedOf = ofs.first()
                selectedAtelier = ofs.first().atelier
            }
        } catch (_: Exception) { }
    }

    fun lookupPalette(code: String) {
        val clean = code.trim().split("|", "\n").firstOrNull()?.trim().orEmpty()
        if (clean.isBlank()) return
        scannedCode = clean
        errorMsg = null
        successMsg = null
        scope.launch {
            loading = true
            try {
                val pal = ApiClient.getPaletteByCode(clean)
                scannedPalette = pal
                selectedLigne = pal.lignes.firstOrNull { it.qteRestanteBase > 0 }
                qtyCount = 1
            } catch (e: Exception) {
                errorMsg = e.message ?: "Palette introuvable"
                scannedPalette = null
            } finally {
                loading = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // STEP 1: ATELIER & OF
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("1. Atelier & OF (SAP)", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = SensusBlue)
                        TextButton(onClick = { showCreateOf = true }) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Nouvel OF", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Injection", "Montage", "Étalonnage").forEach { at ->
                            val active = selectedAtelier == at
                            FilterChip(
                                selected = active,
                                onClick = { selectedAtelier = at },
                                label = { Text(at, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                            )
                        }
                    }

                    if (ofs.isNotEmpty()) {
                        Text("OF En Cours :", fontSize = 11.sp, color = Color(0xFF64748B), fontWeight = FontWeight.Bold)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ofs.take(4).forEach { o ->
                                val isSel = selectedOf?.id == o.id
                                Surface(
                                    onClick = {
                                        selectedOf = o
                                        selectedAtelier = o.atelier
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) Color(0xFFEFF6FF) else Color(0xFFF8FAFC),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (isSel) SensusBlue else Color(0xFFE2E8F0)
                                    )
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${o.numeroOf} • ${o.atelier}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = SensusBlue)
                                        Text("${o.qteSortieTotale.toInt()} / ${o.quantiteOf.toInt()} ${o.unite}", fontSize = 12.sp, color = Color(0xFF059669), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // STEP 2: SCAN PALETTE
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("2. Scanner Palette", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = SensusBlue)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = scannedCode,
                            onValueChange = { scannedCode = it },
                            label = { Text("Code Palette (PAL-xxx)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { lookupPalette(scannedCode) },
                            colors = ButtonDefaults.buttonColors(containerColor = SensusBlue)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Chercher")
                        }
                        FilledTonalButton(onClick = { showScanner = true }) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Scanner")
                        }
                    }
                }
            }
        }

        if (errorMsg != null) {
            item {
                Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFDC2626))
                        Text(errorMsg!!, color = Color(0xFF991B1B), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        if (successMsg != null) {
            item {
                Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF15803D))
                        Text(successMsg!!, color = Color(0xFF166534), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        // STEP 3: CHOOSE EXIT MODE
        val pal = scannedPalette
        if (pal != null) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("3. Sortie — ${pal.codePalette} (${pal.statut})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = SensusBlue)

                        val activeLines = pal.lignes.filter { it.qteRestanteBase > 0 }
                        activeLines.forEach { line ->
                            val isSel = selectedLigne?.id == line.id
                            val full = floor(line.qteRestanteBase / line.contenanceUnitaire.coerceAtLeast(1.0)).toInt()
                            val rem = line.qteRestanteBase - full * line.contenanceUnitaire
                            Surface(
                                onClick = { selectedLigne = line },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) Color(0xFFEFF6FF) else Color(0xFFF8FAFC),
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (isSel) SensusBlue else Color(0xFFE2E8F0))
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                                    Text("${line.articleCode} • Lot ${line.lotFournisseur}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(
                                        if (rem > 0.01) "$full ${line.typeEmballage}(s) + ${rem.toInt()} ${line.uniteBase} (entamé)"
                                        else "$full ${line.typeEmballage}(s) × ${line.contenanceUnitaire.toInt()} ${line.uniteBase}",
                                        fontSize = 12.sp,
                                        color = SensusBlue,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "PALETTE" to "Toute Palette",
                                "EMBALLAGE" to "Carton / Sac",
                                "UNITE_BASE" to "À l'unité"
                            ).forEach { (mode, label) ->
                                FilterChip(
                                    selected = sortieMode == mode,
                                    onClick = { sortieMode = mode },
                                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                )
                            }
                        }

                        if (sortieMode != "PALETTE" && selectedLigne != null) {
                            val line = selectedLigne!!
                            val unitLabel = if (sortieMode == "EMBALLAGE") line.typeEmballage else line.uniteBase
                            val baseOut = if (sortieMode == "EMBALLAGE") qtyCount * line.contenanceUnitaire else qtyCount.toDouble()

                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalIconButton(onClick = { if (qtyCount > 1) qtyCount-- }) {
                                        Icon(Icons.Default.Remove, contentDescription = "-")
                                    }
                                    Text("$qtyCount $unitLabel", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                                    FilledTonalIconButton(onClick = { qtyCount++ }) {
                                        Icon(Icons.Default.Add, contentDescription = "+")
                                    }
                                }
                                Text("= ${baseOut.toInt()} ${line.uniteBase}", fontWeight = FontWeight.Bold, color = SensusBlue, fontSize = 14.sp)
                            }
                        }

                        Button(
                            onClick = {
                                val line = selectedLigne ?: return@Button
                                scope.launch {
                                    loading = true
                                    errorMsg = null
                                    try {
                                        ApiClient.createSortie(
                                            ofId = selectedOf?.id,
                                            numeroOf = selectedOf?.numeroOf,
                                            atelierDestination = selectedAtelier,
                                            paletteId = pal.id,
                                            paletteLigneId = line.id,
                                            modeSortie = sortieMode,
                                            quantite = if (sortieMode == "PALETTE") null else qtyCount.toDouble(),
                                            operateur = user.fullName
                                        )
                                        successMsg = "Sortie enregistrée vers $selectedAtelier !"
                                        lookupPalette(pal.codePalette)
                                    } catch (e: Exception) {
                                        errorMsg = e.message ?: "Erreur sortie"
                                    } finally {
                                        loading = false
                                    }
                                }
                            },
                            enabled = !loading && selectedLigne != null,
                            colors = ButtonDefaults.buttonColors(containerColor = SensusGreen),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("CONFIRMER SORTIE → $selectedAtelier", fontWeight = FontWeight.ExtraBold, color = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showScanner) {
        AlertDialog(
            onDismissRequest = { showScanner = false },
            title = { Text("Scanner QR Palette", fontWeight = FontWeight.Bold) },
            text = {
                Box(Modifier.fillMaxWidth().height(260.dp)) {
                    BarcodeScannerView(onBarcodeScanned = { raw ->
                        showScanner = false
                        lookupPalette(raw)
                    })
                }
            },
            confirmButton = { TextButton(onClick = { showScanner = false }) { Text("Fermer") } }
        )
    }

    if (showCreateOf) {
        var num by remember { mutableStateOf("") }
        var qte by remember { mutableStateOf("") }
        var at by remember { mutableStateOf(selectedAtelier) }
        AlertDialog(
            onDismissRequest = { showCreateOf = false },
            title = { Text("Nouvel OF (SAP)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = num, onValueChange = { num = it }, label = { Text("N° OF (ex: OF-2026-118)") })
                    OutlinedTextField(value = qte, onValueChange = { qte = it }, label = { Text("Quantité OF") })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Injection", "Montage", "Étalonnage").forEach { item ->
                            FilterChip(selected = at == item, onClick = { at = item }, label = { Text(item, fontSize = 11.sp) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val q = qte.toDoubleOrNull() ?: return@Button
                    scope.launch {
                        try {
                            val created = ApiClient.createOrdreFabrication(num, at, q, "pce", user.fullName)
                            ofs = listOf(created) + ofs
                            selectedOf = created
                            selectedAtelier = created.atelier
                            showCreateOf = false
                        } catch (e: Exception) {
                            errorMsg = e.message
                        }
                    }
                }) { Text("Créer") }
            },
            dismissButton = { TextButton(onClick = { showCreateOf = false }) { Text("Annuler") } }
        )
    }
}
