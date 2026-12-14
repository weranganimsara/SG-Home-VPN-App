package com.sghome.vpn

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.sghome.vpn.data.ApiClient
import com.sghome.vpn.model.*
import com.sghome.vpn.ui.components.FloatingLiquidNavBar
import com.sghome.vpn.ui.components.LiquidGlassBackground
import com.sghome.vpn.ui.components.NavTabItem
import com.sghome.vpn.ui.screens.*
import com.sghome.vpn.ui.theme.SGHomeVPNTheme
import com.sghome.vpn.vpn.SGVpnService
import com.sghome.vpn.vpn.VpnState
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SGHomeAppRoot()
        }
    }
}

@Composable
fun SGHomeAppRoot() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("sghome_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var showOnboarding by remember { mutableStateOf(!prefs.getBoolean("onboarding_done", false)) }
    var currentTabId by remember { mutableStateOf("home") }
    var jwtToken by remember { mutableStateOf(prefs.getString("jwt_token", null)) }
    var profile by remember {
        mutableStateOf(
            prefs.getString("user_email", null)?.let { email ->
                UserProfile(email = email, name = prefs.getString("user_name", "SG Home User") ?: "SG Home User")
            }
        )
    }

    var syncedConfigs by remember { mutableStateOf<List<UserConfig>>(emptyList()) }
    var manualConfigs by remember { mutableStateOf(ManualConfigStore.fromJson(prefs.getString("manual_configs", null))) }
    val allConfigs = remember(syncedConfigs, manualConfigs) { syncedConfigs + manualConfigs }

    var favoriteIds by remember { mutableStateOf(AppPrefsStore.loadFavorites(prefs)) }
    var history by remember { mutableStateOf(AppPrefsStore.loadHistory(prefs)) }
    var settings by remember { mutableStateOf(AppPrefsStore.loadSettings(prefs)) }
    var bypassPackages by remember { mutableStateOf(AppPrefsStore.loadBypassPackages(prefs)) }
    var speedHistory by remember { mutableStateOf(AppPrefsStore.loadSpeedHistory(prefs)) }
    var totalVpnBytes by remember { mutableLongStateOf(AppPrefsStore.getTotalVpnBytes(prefs)) }

    var selectedConfig by remember {
        val lastId = AppPrefsStore.getLastConfigId(prefs)
        mutableStateOf(
            manualConfigs.firstOrNull { it.orderId == lastId } ?: manualConfigs.firstOrNull()
        )
    }
    var isSyncing by remember { mutableStateOf(false) }
    val isConnected by VpnState.isConnected.collectAsState()
    val vpnStatusMessage by VpnState.statusMessage.collectAsState()
    val isConnecting = vpnStatusMessage.contains("CONNECTING", ignoreCase = true)

    var showSwitchSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }
    var showSplitTunnelSheet by remember { mutableStateOf(false) }
    var showExplorerSheet by remember { mutableStateOf(false) }

    val lastUsedConfig = remember(allConfigs, history) {
        val recentId = history.firstOrNull()?.orderId
        allConfigs.firstOrNull { it.orderId == recentId }
    }

    fun saveManualConfigs(updated: List<UserConfig>) {
        manualConfigs = updated
        prefs.edit().putString("manual_configs", ManualConfigStore.toJson(updated)).apply()
    }

    fun startVpnService(cfg: UserConfig) {
        val uri = cfg.vlessConfig.trim()
        if (!uri.startsWith("vless://", ignoreCase = true) && !uri.startsWith("ssh://", ignoreCase = true)) {
            Toast.makeText(context, "Supported protocols: vless:// and ssh://", Toast.LENGTH_LONG).show()
            return
        }
        history = AppPrefsStore.recordConnection(prefs, cfg)
        val intent = Intent(context, SGVpnService::class.java).apply {
            action = SGVpnService.ACTION_CONNECT
            putExtra(SGVpnService.EXTRA_CONFIG_URI, cfg.vlessConfig)
            putExtra(SGVpnService.EXTRA_CONFIG_NAME, cfg.network)
            putExtra(SGVpnService.EXTRA_DNS_IP, settings.dnsIp)
            putStringArrayListExtra(SGVpnService.EXTRA_BYPASS_PACKAGES, ArrayList(bypassPackages))
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopVpnService() {
        val intent = Intent(context, SGVpnService::class.java).apply {
            action = SGVpnService.ACTION_DISCONNECT
        }
        context.startService(intent)
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            selectedConfig?.let { startVpnService(it) }
        } else {
            Toast.makeText(context, "VPN permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    fun connectWithConfig(cfg: UserConfig) {
        val prepIntent = VpnService.prepare(context)
        if (prepIntent != null) {
            vpnPermissionLauncher.launch(prepIntent)
        } else {
            startVpnService(cfg)
        }
    }

    val qrLauncher = rememberLauncherForActivityResult(contract = ScanContract()) { result ->
        val raw = result.contents
        if (!raw.isNullOrBlank()) {
            val parsed = ManualConfigStore.parseUriToConfig(raw, "")
            if (parsed != null) {
                saveManualConfigs(listOf(parsed) + manualConfigs)
                selectedConfig = parsed
                if (isConnected) stopVpnService()
                currentTabId = "home"
                Toast.makeText(context, "${parsed.protocol} QR imported!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "QR does not contain a valid vless:// or ssh:// config", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun launchQrScanner() {
        val opts = ScanOptions().apply {
            setPrompt("Scan VLESS or SSH QR Code")
            setBeepEnabled(false)
            setOrientationLocked(true)
        }
        qrLauncher.launch(opts)
    }

    fun syncConfigs(token: String) {
        scope.launch {
            isSyncing = true
            val res = ApiClient.fetchUserConfigs(token)
            isSyncing = false
            res.onSuccess { list ->
                syncedConfigs = list
                val merged = list + manualConfigs
                val lastId = AppPrefsStore.getLastConfigId(prefs)
                if (selectedConfig == null || merged.none { it.orderId == selectedConfig?.orderId }) {
                    selectedConfig = merged.firstOrNull { it.orderId == lastId } ?: merged.firstOrNull()
                }
            }.onFailure { err ->
                Toast.makeText(context, "Sync failed: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(jwtToken) {
        jwtToken?.let { syncConfigs(it) }
    }

    val gso = remember {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(ApiClient.GOOGLE_WEB_CLIENT_ID)
            .requestEmail()
            .build()
    }
    val googleSignInClient = remember { GoogleSignIn.getClient(context, gso) }

    val signInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val idToken = account.idToken
            if (idToken.isNullOrBlank()) {
                Toast.makeText(context, "Google ID Token not returned (check SHA-1 in Cloud Console)", Toast.LENGTH_LONG).show()
                return@rememberLauncherForActivityResult
            }
            scope.launch {
                isSyncing = true
                val authRes = ApiClient.loginWithGoogle(idToken)
                isSyncing = false
                authRes.onSuccess { auth ->
                    jwtToken = auth.token
                    profile = auth.profile
                    prefs.edit()
                        .putString("jwt_token", auth.token)
                        .putString("user_email", auth.profile.email)
                        .putString("user_name", auth.profile.name)
                        .apply()
                    syncConfigs(auth.token)
                    Toast.makeText(context, "Welcome ${auth.profile.name}!", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, "Login error: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        } catch (e: ApiException) {
            Toast.makeText(context, "Google Sign-In failed (${e.statusCode})", Toast.LENGTH_LONG).show()
        }
    }

    val navTabs = remember {
        listOf(
            NavTabItem("home", "Home", Icons.Rounded.Home),
            NavTabItem("configs", "Configs", Icons.Rounded.Tune),
            NavTabItem("get_vpn", "Get VPN", Icons.Rounded.ShoppingBag),
            NavTabItem("speed", "Speed", Icons.Rounded.Speed),
            NavTabItem("account", "Account", Icons.Rounded.Person)
        )
    }

    SGHomeVPNTheme(isLightMode = settings.isLightMode) {
    LiquidGlassBackground(
        darkIntensity = settings.darkIntensity,
        isConnected = isConnected,
        isConnecting = isConnecting,
        themePreset = settings.themePreset,
        reducedMotion = settings.reducedMotion
    ) {
        if (showOnboarding) {
            OnboardingScreen(
                onFinish = {
                    prefs.edit().putBoolean("onboarding_done", true).apply()
                    showOnboarding = false
                }
            )
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    FloatingLiquidNavBar(
                        tabs = navTabs,
                        selectedId = currentTabId,
                        hapticEnabled = settings.hapticEnabled,
                        onSelect = { currentTabId = it }
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding())
                ) {
                    Crossfade(
                        targetState = currentTabId,
                        animationSpec = tween(if (settings.reducedMotion) 50 else 240),
                        label = "tabTransition"
                    ) { tab ->
                        when (tab) {
                            "home" -> HomeScreen(
                                isConnected = isConnected,
                                statusMessage = vpnStatusMessage,
                                selectedConfig = selectedConfig,
                                lastUsedConfig = lastUsedConfig,
                                configCount = allConfigs.size,
                                isLoggedIn = profile != null,
                                settings = settings,
                                onToggleConnect = {
                                    val cfg = selectedConfig
                                    if (cfg == null) {
                                        Toast.makeText(context, "Please select or import a config first!", Toast.LENGTH_SHORT).show()
                                        currentTabId = "configs"
                                    } else if (isConnected) {
                                        stopVpnService()
                                    } else {
                                        connectWithConfig(cfg)
                                    }
                                },
                                onQuickReconnect = { recent ->
                                    selectedConfig = recent
                                    connectWithConfig(recent)
                                },
                                onOpenSwitch = {
                                    if (allConfigs.isNotEmpty()) {
                                        showSwitchSheet = true
                                    } else {
                                        currentTabId = "configs"
                                    }
                                },
                                onOpenSecurity = { showSecuritySheet = true },
                                onOpenExplorer = {
                                    if (allConfigs.isNotEmpty()) showExplorerSheet = true
                                    else currentTabId = "configs"
                                },
                                onRecordBytes = { delta ->
                                    totalVpnBytes = AppPrefsStore.addTotalVpnBytes(prefs, delta)
                                },
                                onOpenSettings = { showSettingsSheet = true }
                            )

                            "configs" -> ConfigsScreen(
                                allConfigs = allConfigs,
                                favoriteIds = favoriteIds,
                                history = history,
                                selectedConfig = selectedConfig,
                                onImportConfig = { rawUri, name ->
                                    val parsed = ManualConfigStore.parseUriToConfig(rawUri, name)
                                    if (parsed == null) {
                                        Toast.makeText(context, "Invalid link! Paste a vless:// or ssh:// config", Toast.LENGTH_SHORT).show()
                                        false
                                    } else {
                                        saveManualConfigs(listOf(parsed) + manualConfigs)
                                        selectedConfig = parsed
                                        if (isConnected) stopVpnService()
                                        Toast.makeText(context, "${parsed.protocol} config imported!", Toast.LENGTH_SHORT).show()
                                        true
                                    }
                                },
                                onScanQr = { launchQrScanner() },
                                onSelectConfig = { cfg ->
                                    selectedConfig = cfg
                                    if (isConnected) stopVpnService()
                                    currentTabId = "home"
                                },
                                onToggleFavorite = { id ->
                                    val next = favoriteIds.toMutableSet()
                                    if (!next.add(id)) next.remove(id)
                                    favoriteIds = next
                                    AppPrefsStore.saveFavorites(prefs, next)
                                },
                                onDeleteManual = { cfg ->
                                    val updated = manualConfigs.filterNot { it.orderId == cfg.orderId }
                                    saveManualConfigs(updated)
                                    if (selectedConfig?.orderId == cfg.orderId) {
                                        selectedConfig = (syncedConfigs + updated).firstOrNull()
                                        if (isConnected) stopVpnService()
                                    }
                                },
                                onClearHistory = {
                                    AppPrefsStore.clearHistory(prefs)
                                    history = emptyList()
                                }
                            )

                            "get_vpn" -> GetVpnScreen(
                                isLoggedIn = profile != null,
                                isSyncing = isSyncing,
                                onBuyClick = {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ApiClient.BASE_URL)))
                                },
                                onSyncClick = {
                                    val t = jwtToken
                                    if (t != null) syncConfigs(t)
                                    else currentTabId = "account"
                                }
                            )

                            "speed" -> SpeedTestScreen(
                                speedHistory = speedHistory,
                                onRecordTest = { ping, jitter, mbps ->
                                    speedHistory = AppPrefsStore.recordSpeedTest(prefs, ping, jitter, mbps)
                                }
                            )

                            "account" -> AccountScreen(
                                profile = profile,
                                configs = syncedConfigs,
                                isSyncing = isSyncing,
                                settings = settings,
                                onUpdateSettings = { next ->
                                    settings = next
                                    AppPrefsStore.saveSettings(prefs, next)
                                },
                                onGoogleSignIn = { signInLauncher.launch(googleSignInClient.signInIntent) },
                                onSync = { jwtToken?.let { syncConfigs(it) } },
                                onOpenSettings = { showSettingsSheet = true },
                                onOpenSupport = {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ApiClient.BASE_URL)))
                                },
                                onLogout = {
                                    googleSignInClient.signOut()
                                    prefs.edit()
                                        .remove("jwt_token")
                                        .remove("user_email")
                                        .remove("user_name")
                                        .apply()
                                    jwtToken = null
                                    profile = null
                                    syncedConfigs = emptyList()
                                    if (selectedConfig?.isManual == false) {
                                        selectedConfig = manualConfigs.firstOrNull()
                                        if (isConnected) stopVpnService()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    }

    if (showSwitchSheet) {
        ServerSelectionSheet(
            allConfigs = allConfigs,
            favoriteIds = favoriteIds,
            selectedConfig = selectedConfig,
            onSelect = { cfg ->
                selectedConfig = cfg
                if (isConnected) stopVpnService()
                showSwitchSheet = false
            },
            onToggleFavorite = { id ->
                val next = favoriteIds.toMutableSet()
                if (!next.add(id)) next.remove(id)
                favoriteIds = next
                AppPrefsStore.saveFavorites(prefs, next)
            },
            onDismiss = { showSwitchSheet = false }
        )
    }

    if (showSecuritySheet) {
        SecurityCenterSheet(
            isConnected = isConnected,
            activeProtocol = selectedConfig?.protocol ?: "NONE",
            totalVpnBytes = totalVpnBytes,
            settings = settings,
            bypassCount = bypassPackages.size,
            onUpdateSettings = { next ->
                settings = next
                AppPrefsStore.saveSettings(prefs, next)
            },
            onOpenSplitTunnel = {
                showSecuritySheet = false
                showSplitTunnelSheet = true
            },
            onDismiss = { showSecuritySheet = false }
        )
    }

    if (showSplitTunnelSheet) {
        SplitTunnelSheet(
            bypassPackages = bypassPackages,
            onTogglePackage = { pkg ->
                val next = bypassPackages.toMutableSet()
                if (!next.add(pkg)) next.remove(pkg)
                bypassPackages = next
                AppPrefsStore.saveBypassPackages(prefs, next)
            },
            onDismiss = { showSplitTunnelSheet = false }
        )
    }

    if (showExplorerSheet) {
        ServerExplorerSheet(
            allConfigs = allConfigs,
            favoriteIds = favoriteIds,
            selectedConfig = selectedConfig,
            isConnected = isConnected,
            onSelect = { cfg ->
                selectedConfig = cfg
                if (isConnected) stopVpnService()
                showExplorerSheet = false
            },
            onToggleFavorite = { id ->
                val next = favoriteIds.toMutableSet()
                if (!next.add(id)) next.remove(id)
                favoriteIds = next
                AppPrefsStore.saveFavorites(prefs, next)
            },
            onDismiss = { showExplorerSheet = false }
        )
    }

    if (showSettingsSheet) {
        SettingsAndSupportSheet(
            settings = settings,
            onUpdateSettings = { next ->
                settings = next
                AppPrefsStore.saveSettings(prefs, next)
            },
            onOpenSupport = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ApiClient.BASE_URL)))
            },
            onReplayOnboarding = {
                showSettingsSheet = false
                showOnboarding = true
            },
            onDismiss = { showSettingsSheet = false }
        )
    }
}
