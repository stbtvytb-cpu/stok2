package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.data.AppSettings
import com.example.data.InventoryRepository
import com.example.data.LocalOfflineRepository
import com.example.data.NetworkMonitor
import com.example.data.SettingsStore
import com.example.data.StokKuDatabase
import com.example.data.ThemeMode
import com.example.ui.InventoryViewModel
import com.example.ui.screens.StokKuApp
import com.example.ui.theme.StokKuTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val PREFS_NAME = "stokku_prefs"
private const val KEY_OFFLINE_MODE = "offline_mode_enabled"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val appContext = LocalContext.current.applicationContext
            val settingsStore = remember(appContext) { SettingsStore(appContext) }
            val settings by settingsStore.settings.collectAsStateWithLifecycle()
            DisposableEffect(Unit) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                    navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                )
                onDispose {}
            }

            StokKuTheme(
                darkTheme = true,
                dynamicColor = settings.dynamicColor,
            ) {
                AppNavigation(
                    settings = settings,
                    settingsStore = settingsStore,
                )
            }
        }
    }
}

@Composable
fun AppNavigation(
    settings: AppSettings,
    settingsStore: SettingsStore,
    auth: FirebaseAuth = Firebase.auth,
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    var isOfflineMode by remember {
        mutableStateOf(prefs.getBoolean(KEY_OFFLINE_MODE, false))
    }

    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    LaunchedEffect(isOfflineMode) {
        if (auth.currentUser == null && !isOfflineMode) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope,
            )
        }
    }

    val user = currentUser
    when {
        user != null -> {
            key(user.uid) {
                val viewModel: InventoryViewModel = viewModel(
                    key = user.uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val databaseId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(databaseId)
                            val networkMonitor = NetworkMonitor(app)
                            val localDao = StokKuDatabase.getInstance(app).localInventoryDao()
                            val cloudRepo = InventoryRepository(
                                db = db,
                                auth = auth,
                                networkMonitor = networkMonitor,
                            )
                            InventoryViewModel(
                                repository = cloudRepo,
                                currentUserId = user.uid,
                                isLocalOfflineMode = false,
                                networkMonitor = networkMonitor,
                                localDao = localDao,
                                cloudSyncRepository = cloudRepo,
                            )
                        }
                    },
                )
                StokKuApp(
                    user = user,
                    isLocalOfflineMode = false,
                    viewModel = viewModel,
                    settings = settings,
                    onSetThemeMode = settingsStore::setThemeMode,
                    onSetDynamicColor = settingsStore::setDynamicColor,
                    onSetDefaultMinStock = settingsStore::setDefaultMinStock,
                    onSetShowLowStockAlerts = settingsStore::setShowLowStockAlerts,
                    onSetConfirmBeforeDelete = settingsStore::setConfirmBeforeDelete,
                    onSetUseSackUnit = settingsStore::setUseSackUnit,
                    onSetSackWeightKg = settingsStore::setSackWeightKg,
                    onUpdateProfile = settingsStore::updateProfile,
                    onSwitchToCloudSignIn = {},
                )
            }
        }

        isOfflineMode -> {
            key(LocalOfflineRepository.OFFLINE_USER_ID) {
                val viewModel: InventoryViewModel = viewModel(
                    key = LocalOfflineRepository.OFFLINE_USER_ID,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val networkMonitor = NetworkMonitor(app)
                            val localDao = StokKuDatabase.getInstance(app).localInventoryDao()
                            InventoryViewModel(
                                repository = LocalOfflineRepository(localDao),
                                currentUserId = LocalOfflineRepository.OFFLINE_USER_ID,
                                isLocalOfflineMode = true,
                                networkMonitor = networkMonitor,
                                localDao = localDao,
                            )
                        }
                    },
                )
                StokKuApp(
                    user = null,
                    isLocalOfflineMode = true,
                    viewModel = viewModel,
                    settings = settings,
                    onSetThemeMode = settingsStore::setThemeMode,
                    onSetDynamicColor = settingsStore::setDynamicColor,
                    onSetDefaultMinStock = settingsStore::setDefaultMinStock,
                    onSetShowLowStockAlerts = settingsStore::setShowLowStockAlerts,
                    onSetConfirmBeforeDelete = settingsStore::setConfirmBeforeDelete,
                    onSetUseSackUnit = settingsStore::setUseSackUnit,
                    onSetSackWeightKg = settingsStore::setSackWeightKg,
                    onUpdateProfile = settingsStore::updateProfile,
                    onSwitchToCloudSignIn = {
                        prefs.edit().putBoolean(KEY_OFFLINE_MODE, false).apply()
                        isOfflineMode = false
                    },
                )
            }
        }

        else -> {
            AuthScreen(
                onAuthSuccess = {
                    prefs.edit().putBoolean(KEY_OFFLINE_MODE, false).apply()
                    isOfflineMode = false
                },
                onUseOfflineMode = {
                    prefs.edit().putBoolean(KEY_OFFLINE_MODE, true).apply()
                    isOfflineMode = true
                },
            )
        }
    }
}
