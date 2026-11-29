package com.sensus.tracabilite

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("sensus_prefs", Context.MODE_PRIVATE)
        val savedUrl = prefs.getString("server_url", "http://192.168.1.253:1000") ?: "http://192.168.1.253:1000"
        ApiClient.baseUrl = savedUrl

        val savedUserId = prefs.getInt("user_id", -1)
        val initialUser = if (savedUserId > 0) {
            User(
                id = savedUserId,
                username = prefs.getString("username", "") ?: "",
                fullName = prefs.getString("full_name", "") ?: "",
                role = prefs.getString("role", "magasin") ?: "magasin"
            )
        } else null

        setContent {
            MaterialTheme {
                var currentUser by remember { mutableStateOf(initialUser) }
                var selectedBonIdForDetail by remember { mutableStateOf<Int?>(null) }
                var selectedBonForScanner by remember { mutableStateOf<BonReception?>(null) }

                when {
                    currentUser == null -> {
                        LoginScreen(
                            initialUrl = savedUrl,
                            onLoginSuccess = { user, url ->
                                prefs.edit()
                                    .putString("server_url", url)
                                    .putInt("user_id", user.id)
                                    .putString("username", user.username)
                                    .putString("full_name", user.fullName)
                                    .putString("role", user.role)
                                    .apply()
                                currentUser = user
                            }
                        )
                    }
                    selectedBonForScanner != null -> {
                        CaisseScannerScreen(
                            bon = selectedBonForScanner!!,
                            user = currentUser!!,
                            onBack = { selectedBonForScanner = null },
                            onValidated = {
                                selectedBonForScanner = null
                                selectedBonIdForDetail = null
                            }
                        )
                    }
                    selectedBonIdForDetail != null -> {
                        BonDetailScreen(
                            bonId = selectedBonIdForDetail!!,
                            user = currentUser!!,
                            onBack = { selectedBonIdForDetail = null },
                            onOpenScanner = { bon -> selectedBonForScanner = bon },
                            onChanged = {}
                        )
                    }
                    else -> {
                        MainShellScreen(
                            user = currentUser!!,
                            onOpenDetail = { id -> selectedBonIdForDetail = id },
                            onOpenScanner = { bon -> selectedBonForScanner = bon },
                            onLogout = {
                                prefs.edit().remove("user_id").apply()
                                currentUser = null
                            }
                        )
                    }
                }
            }
        }
    }
}
