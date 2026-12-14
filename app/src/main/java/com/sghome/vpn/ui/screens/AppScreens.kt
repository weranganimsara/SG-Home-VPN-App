package com.sghome.vpn.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.TrafficStats
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sghome.vpn.data.ApiClient
import com.sghome.vpn.data.NetworkInspector
import com.sghome.vpn.model.AppSettings
import com.sghome.vpn.model.ConnectionHistoryEntry
import com.sghome.vpn.model.SpeedTestRecord
import com.sghome.vpn.model.UserConfig
import com.sghome.vpn.model.UserProfile
import com.sghome.vpn.ui.components.LiquidConnectOrb
import com.sghome.vpn.ui.components.LiquidGlassCard
import com.sghome.vpn.ui.components.LiveSpeedSparkline
import com.sghome.vpn.ui.components.SpeedArcGauge
import com.sghome.vpn.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    isConnected: Boolean,
    statusMessage: String,
    selectedConfig: UserConfig?,
    lastUsedConfig: UserConfig?,
    configCount: Int,
    isLoggedIn: Boolean,
    settings: AppSettings,
    onToggleConnect: () -> Unit,
    onQuickReconnect: (UserConfig) -> Unit,
    onOpenSwitch: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenExplorer: () -> Unit,
    onRecordBytes: (Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    var rxSpeedText by remember { mutableStateOf("0 B/s") }
    var txSpeedText by remember { mutableStateOf("0 B/s") }
    var rxSamples by remember { mutableStateOf(List(20) { 0f }) }

    val isConnecting = statusMessage.contains("CONNECTING", ignoreCase = true)

    LaunchedEffect(isConnected) {
        if (isConnected) {
            elapsedSeconds = 0L
            var lastRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var lastTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            while (true) {
                delay(1000L)
                elapsedSeconds++
                val curRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                val curTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                val deltaRx = (curRx - lastRx).coerceAtLeast(0L)
                val deltaTx = (curTx - lastTx).coerceAtLeast(0L)
                rxSpeedText = formatSpeed(deltaRx)
                txSpeedText = formatSpeed(deltaTx)
                rxSamples = (rxSamples.drop(1) + (deltaRx / 1024f))
                if (deltaRx + deltaTx > 0L) onRecordBytes(deltaRx + deltaTx)
                lastRx = curRx
                lastTx = curTx
            }
        } else {
            elapsedSeconds = 0L
            rxSpeedText = "0 B/s"
            txSpeedText = "0 B/s"
            rxSamples = List(20) { 0f }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "SG HOME",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = if (isConnected) "Protected • ${formatDuration(elapsedSeconds)}" else statusMessage,
                    color = if (isConnected) ConnectedGreen else if (statusMessage.startsWith("ERROR")) DangerRed else TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = TextPrimary, modifier = Modifier.size(20.dp))
            }
        }

        // Center Connect Orb + Quick Reconnect
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LiquidConnectOrb(
                isConnected = isConnected,
                isConnecting = isConnecting,
                reducedMotion = settings.reducedMotion,
                hapticEnabled = settings.hapticEnabled,
                onClick = onToggleConnect
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = "Connect",
                    tint = when {
                        isConnected -> ConnectedGreen
                        isConnecting -> WarningAmber
                        else -> NeonCyan
                    },
                    modifier = Modifier.size(54.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        isConnected -> "CONNECTED"
                        isConnecting -> "CONNECTING"
                        else -> "CONNECT"
                    },
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                if (isConnected) {
                    Text(
                        text = formatDuration(elapsedSeconds),
                        color = ConnectedGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            AnimatedVisibility(visible = !isConnected && !isConnecting && lastUsedConfig != null && lastUsedConfig.orderId != selectedConfig?.orderId) {
                lastUsedConfig?.let { recent ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(NeonCyan.copy(alpha = 0.14f))
                            .border(1.dp, NeonCyan.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                            .clickable { onQuickReconnect(recent) }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Replay, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Quick Reconnect: ${recent.username}", color = NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Bottom Telemetry + Active Server Selector
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LiquidGlassCard(modifier = Modifier.weight(1f), cornerRadius = 20.dp) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("DOWNLOAD", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(rxSpeedText, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                LiquidGlassCard(modifier = Modifier.weight(1f), cornerRadius = 20.dp) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = ConnectedGreen, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("UPLOAD", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(txSpeedText, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isConnected && !settings.reducedMotion) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("LIVE THROUGHPUT", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("${selectedConfig?.protocol ?: "VLESS"} • TUN0", color = ConnectedGreen, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LiveSpeedSparkline(
                            samples = rxSamples,
                            lineColor = NeonCyan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassCard(modifier = Modifier.weight(1f), cornerRadius = 16.dp, onClick = onOpenSecurity) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = ConnectedGreen, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Security", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                LiquidGlassCard(modifier = Modifier.weight(1f), cornerRadius = 16.dp, onClick = onOpenExplorer) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Radar, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Explorer", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                accentBorder = if (selectedConfig != null) NeonCyan else null,
                onClick = onOpenSwitch
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(NeonCyan.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Public, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(22.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedConfig?.network ?: "Select Server / Config",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = selectedConfig?.let { "${it.protocol} • ${it.username}" }
                                ?: if (isLoggedIn) "Tap to choose or import a config" else "Sign in or paste VLESS / SSH",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (configCount > 1) "SWITCH ($configCount)" else if (selectedConfig != null) "ACTIVE" else "OPEN",
                        color = NeonCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun ConfigsScreen(
    allConfigs: List<UserConfig>,
    favoriteIds: Set<String>,
    history: List<ConnectionHistoryEntry>,
    selectedConfig: UserConfig?,
    onImportConfig: (String, String) -> Boolean,
    onScanQr: () -> Unit,
    onSelectConfig: (UserConfig) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteManual: (UserConfig) -> Unit,
    onClearHistory: () -> Unit
) {
    val context = LocalContext.current
    var uriInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }
    var filterMode by remember { mutableStateOf("ALL") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Configs", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable { showHistory = !showHistory }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (showHistory) Icons.Rounded.Tune else Icons.Rounded.History,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showHistory) "Configs" else "History (${history.size})",
                    color = NeonCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (showHistory) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("RECENT CONNECTIONS", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (history.isNotEmpty()) {
                    Text(
                        text = "Clear",
                        color = DangerRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onClearHistory() }
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (history.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No connection history yet.", color = TextSecondary)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(history) { item ->
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text("${item.protocol} • ${item.timestamp}", color = TextSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Label (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = uriInput,
                        onValueChange = { uriInput = it },
                        label = { Text("Paste vless:// or ssh:// link") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = cm.primaryClip?.getItemAt(0)?.text?.toString()
                                if (!clip.isNullOrBlank()) {
                                    uriInput = clip.trim()
                                } else {
                                    Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Paste", color = NeonCyan, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onScanQr,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan QR", tint = NeonCyan, modifier = Modifier.size(18.dp))
                        }
                        Button(
                            onClick = {
                                if (onImportConfig(uriInput, nameInput)) {
                                    uriInput = ""
                                    nameInput = ""
                                }
                            },
                            modifier = Modifier.weight(1.2f),
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color(0xFF04101A)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Import", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All", "FAV" to "★ Fav", "VLESS" to "VLESS", "SSH" to "SSH").forEach { (key, label) ->
                    val active = filterMode == key
                    Text(
                        text = label,
                        color = if (active) Color(0xFF04101A) else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) NeonCyan else Color.White.copy(alpha = 0.08f))
                            .clickable { filterMode = key }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            val filteredConfigs = remember(allConfigs, favoriteIds, filterMode) {
                allConfigs.filter {
                    when (filterMode) {
                        "FAV" -> favoriteIds.contains(it.orderId)
                        "VLESS" -> it.protocol.equals("VLESS", ignoreCase = true)
                        "SSH" -> it.protocol.equals("SSH", ignoreCase = true)
                        else -> true
                    }
                }.sortedByDescending { favoriteIds.contains(it.orderId) }
            }

            if (filteredConfigs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No configs match this filter.", color = TextSecondary, textAlign = TextAlign.Center)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(filteredConfigs, key = { it.orderId }) { cfg ->
                        val isSelected = cfg.orderId == selectedConfig?.orderId
                        val isFav = favoriteIds.contains(cfg.orderId)
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp,
                            accentBorder = if (isSelected) NeonCyan else null,
                            onClick = { onSelectConfig(cfg) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onToggleFavorite(cfg.orderId) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                        contentDescription = "Favorite",
                                        tint = if (isFav) WarningAmber else TextSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cfg.network,
                                        color = if (isSelected) NeonCyan else TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text("${cfg.protocol} • ${cfg.plan}", color = TextSecondary, fontSize = 12.sp)
                                }
                                if (cfg.isManual) {
                                    IconButton(onClick = { onDeleteManual(cfg) }, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = DangerRed, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Text(
                                    text = if (isSelected) "ACTIVE" else "USE",
                                    color = if (isSelected) ConnectedGreen else NeonCyan,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class StorePackage(
    val title: String,
    val subtitle: String,
    val badge: String,
    val accent: Color
)

@Composable
fun GetVpnScreen(
    isLoggedIn: Boolean,
    isSyncing: Boolean,
    onBuyClick: () -> Unit,
    onSyncClick: () -> Unit
) {
    val packages = remember {
        listOf(
            StorePackage("Dialog Zoom", "VLESS • High-Speed Bypass", "POPULAR", NeonCyan),
            StorePackage("Mobitel Zoom & All IP", "VLESS & SSH • Apple & Android", "FAST", ConnectedGreen),
            StorePackage("SLT Fibre / Zoom", "VLESS • Low-Latency Gaming", "ULTRA", NeonBlue),
            StorePackage("Hutch Gaming / Zoom", "VLESS • Unlimited Stability", "VALUE", WarningAmber),
            StorePackage("Airtel Freedom", "VLESS • Direct Bypass", "NEW", Color(0xFFA855F7))
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Text("SG Home Store", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Tap any package to order on paid.sghome.space", color = TextSecondary, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(14.dp))

        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp, accentBorder = NeonCyan) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(NeonCyan.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(24.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Order Online", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Instant delivery on paid.sghome.space", color = TextSecondary, fontSize = 12.sp)
                }
                Button(
                    onClick = onBuyClick,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color(0xFF04101A)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Visit Site", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text("AVAILABLE VIP PACKAGES", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(packages) { pkg ->
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 20.dp,
                    accentBorder = pkg.accent,
                    onClick = onBuyClick
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(pkg.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = pkg.accent, modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(pkg.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = pkg.badge,
                                    color = pkg.accent,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(pkg.accent.copy(alpha = 0.16f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(pkg.subtitle, color = TextSecondary, fontSize = 12.sp)
                        }
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open Store", tint = NeonCyan, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun SpeedTestScreen(
    speedHistory: List<SpeedTestRecord>,
    onRecordTest: (Int, Int, Double) -> Unit
) {
    val scope = rememberCoroutineScope()
    var isTesting by remember { mutableStateOf(false) }
    var testPhase by remember { mutableStateOf("") }
    var pingMs by remember { mutableIntStateOf(0) }
    var jitterMs by remember { mutableIntStateOf(0) }
    var downloadMbps by remember { mutableDoubleStateOf(0.0) }
    var uploadMbps by remember { mutableDoubleStateOf(0.0) }

    val animatedMbps by animateFloatAsState(
        targetValue = downloadMbps.toFloat(),
        animationSpec = tween(700),
        label = "mbpsAnim"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Speed Test Lab", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isTesting && testPhase.isNotBlank()) testPhase else "Real-time latency, jitter, download & upload",
            color = if (isTesting) NeonCyan else TextSecondary,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(14.dp))

        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 28.dp, accentBorder = NeonCyan) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SpeedArcGauge(
                    mbps = animatedMbps,
                    pingMs = pingMs,
                    jitterMs = jitterMs,
                    isTesting = isTesting
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LiquidGlassCard(modifier = Modifier.weight(1f), cornerRadius = 18.dp) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("DOWNLOAD", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (downloadMbps > 0.0) "%.1f Mbps".format(downloadMbps) else "--",
                        color = NeonCyan,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            LiquidGlassCard(modifier = Modifier.weight(1f), cornerRadius = 18.dp) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("UPLOAD", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (uploadMbps > 0.0) "%.1f Mbps".format(uploadMbps) else "--",
                        color = ConnectedGreen,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = {
                scope.launch {
                    isTesting = true
                    testPhase = "Measuring Ping & Jitter..."
                    val (p, j) = NetworkInspector.measurePingAndJitter("1.1.1.1", 443)
                    pingMs = p
                    jitterMs = j
                    testPhase = "Testing Download Speed..."
                    downloadMbps = ApiClient.measureDownloadMbps { live ->
                        downloadMbps = live
                    }
                    testPhase = "Testing Upload Speed..."
                    uploadMbps = ApiClient.measureUploadMbps { live ->
                        uploadMbps = live
                    }
                    testPhase = ""
                    isTesting = false
                    onRecordTest(pingMs, jitterMs, downloadMbps)
                }
            },
            enabled = !isTesting,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color(0xFF04101A)),
            shape = RoundedCornerShape(18.dp)
        ) {
            if (isTesting) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color(0xFF04101A), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(if (isTesting) "Testing..." else "Run Speed Test", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        if (speedHistory.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text("RECENT TESTS", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(6.dp))
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(speedHistory) { rec ->
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 14.dp) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("%.1f Mbps".format(rec.downloadMbps), color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("${rec.pingMs}ms • Jitter ${rec.jitterMs}ms", color = ConnectedGreen, fontSize = 12.sp)
                            Text(rec.timestamp, color = TextMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountScreen(
    profile: UserProfile?,
    configs: List<UserConfig>,
    isSyncing: Boolean,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onGoogleSignIn: () -> Unit,
    onSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSupport: () -> Unit,
    onLogout: () -> Unit
) {
    val avatarIcons = listOf(
        Icons.Rounded.Shield,
        Icons.Rounded.Bolt,
        Icons.Rounded.RocketLaunch,
        Icons.Rounded.Public,
        Icons.Rounded.Star
    )
    var showEditProfile by remember { mutableStateOf(false) }
    var editNameInput by remember(settings.customNickname, profile?.name) {
        mutableStateOf(settings.customNickname.ifBlank { profile?.name ?: "" })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Account", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = { onUpdateSettings(settings.copy(isLightMode = !settings.isLightMode)) },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                ) {
                    Icon(
                        imageVector = if (settings.isLightMode) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                        contentDescription = "Toggle Theme",
                        tint = NeonCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = TextPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (profile == null) {
            val activeAvatar = avatarIcons.getOrElse(settings.avatarIndex) { Icons.Rounded.Shield }
            val shownName = settings.customNickname.ifBlank { "SG Home User" }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp, accentBorder = NeonCyan) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(NeonCyan.copy(alpha = 0.16f))
                                .clickable { showEditProfile = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(activeAvatar, contentDescription = "Avatar", tint = NeonCyan, modifier = Modifier.size(28.dp))
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(shownName, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("SG Home VPN • Standalone Edition", color = TextSecondary, fontSize = 12.sp)
                        }
                        IconButton(onClick = { showEditProfile = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit Profile", tint = NeonCyan, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp, accentBorder = ConnectedGreen) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ConnectedGreen, modifier = Modifier.size(32.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("VIP Portal Sync — Coming Soon", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Paid site account sync & VIP portal login will arrive in the next update. Import your VLESS / SSH configs in the Configs tab anytime!",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Appearance Mode", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(if (settings.isLightMode) "Light Frosted Glass" else "Dark Cyberverse", color = TextSecondary, fontSize = 12.sp)
                        }
                        Switch(
                            checked = settings.isLightMode,
                            onCheckedChange = { onUpdateSettings(settings.copy(isLightMode = it)) }
                        )
                    }
                }

                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, onClick = onOpenSupport) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = NeonCyan)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Need Help or New Package?", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text("Open paid.sghome.space support", color = TextSecondary, fontSize = 12.sp)
                        }
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        } else {
            val activeAvatar = avatarIcons.getOrElse(settings.avatarIndex) { Icons.Rounded.Shield }
            val shownName = settings.customNickname.ifBlank { profile.name }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp, accentBorder = ConnectedGreen) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(NeonCyan.copy(alpha = 0.16f))
                            .clickable { showEditProfile = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(activeAvatar, contentDescription = "Avatar", tint = NeonCyan, modifier = Modifier.size(28.dp))
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(shownName, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(profile.email, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Active Packages: ${configs.size}", color = ConnectedGreen, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                    IconButton(onClick = { showEditProfile = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Profile", tint = NeonCyan, modifier = Modifier.size(20.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(configs) { cfg ->
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(cfg.network, color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("User: ${cfg.username}", color = TextPrimary, fontSize = 13.sp)
                            Text("Plan: ${cfg.plan}", color = TextSecondary, fontSize = 12.sp)
                            if (cfg.expiryDate.isNotBlank()) {
                                Text("Expires: ${cfg.expiryDate}", color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onSync,
                    enabled = !isSyncing,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (isSyncing) "Syncing..." else "Refresh", color = NeonCyan, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onLogout,
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Logout", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showEditProfile) {
        AlertDialog(
            onDismissRequest = { showEditProfile = false },
            containerColor = Color(0xFF0F172A),
            title = { Text("Customize Profile", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = editNameInput,
                        onValueChange = { editNameInput = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Choose Avatar Badge", color = Color(0xFF94A3B8), fontSize = 12.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        avatarIcons.forEachIndexed { idx, icon ->
                            val selected = settings.avatarIndex == idx
                            IconButton(
                                onClick = { onUpdateSettings(settings.copy(avatarIndex = idx)) },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) NeonCyan.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f))
                            ) {
                                Icon(icon, contentDescription = null, tint = if (selected) NeonCyan else Color.White)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateSettings(settings.copy(customNickname = editNameInput.trim()))
                        showEditProfile = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black)
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfile = false }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerSelectionSheet(
    allConfigs: List<UserConfig>,
    favoriteIds: Set<String>,
    selectedConfig: UserConfig?,
    onSelect: (UserConfig) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(allConfigs, favoriteIds, query) {
        allConfigs
            .filter {
                query.isBlank() ||
                    it.network.contains(query, ignoreCase = true) ||
                    it.username.contains(query, ignoreCase = true)
            }
            .sortedByDescending { favoriteIds.contains(it.orderId) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF0C1322)) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Select Server / Config", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search configs...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.orderId }) { cfg ->
                    val isSelected = cfg.orderId == selectedConfig?.orderId
                    val isFav = favoriteIds.contains(cfg.orderId)
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 16.dp,
                        accentBorder = if (isSelected) NeonCyan else null,
                        onClick = { onSelect(cfg) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { onToggleFavorite(cfg.orderId) }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isFav) WarningAmber else TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cfg.network, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                Text("${cfg.protocol} • ${cfg.username}", color = TextSecondary, fontSize = 12.sp)
                            }
                            if (isSelected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = NeonCyan)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAndSupportSheet(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onOpenSupport: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF0C1322)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Settings & Support", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)

            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Haptic Feedback", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text("Tactile vibration on connect & tabs", color = TextSecondary, fontSize = 12.sp)
                        }
                        Switch(
                            checked = settings.hapticEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(hapticEnabled = it)) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Reduced Motion", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text("Minimize rotating ring & glow motion", color = TextSecondary, fontSize = 12.sp)
                        }
                        Switch(
                            checked = settings.reducedMotion,
                            onCheckedChange = { onUpdateSettings(settings.copy(reducedMotion = it)) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Deep Obsidian Dark", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text("OLED-friendly ultra-dark backdrop", color = TextSecondary, fontSize = 12.sp)
                        }
                        Switch(
                            checked = settings.darkIntensity >= 0.9f,
                            onCheckedChange = { onUpdateSettings(settings.copy(darkIntensity = if (it) 1.0f else 0.5f)) }
                        )
                    }

                    Text("THEME STUDIO", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "CYBER_CYAN" to "Cyber Cyan",
                            "AURORA_VIOLET" to "Aurora",
                            "EMERALD_MATRIX" to "Emerald"
                        ).forEach { (preset, label) ->
                            val active = settings.themePreset == preset
                            Text(
                                text = label,
                                color = if (active) Color(0xFF04101A) else TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) NeonCyan else Color.White.copy(alpha = 0.08f))
                                    .clickable { onUpdateSettings(settings.copy(themePreset = preset)) }
                                    .padding(vertical = 8.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp, onClick = onOpenSupport) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = NeonCyan)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Help & Support", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text("Visit paid.sghome.space for WhatsApp & Telegram support", color = TextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp, onClick = onReplayOnboarding) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ConnectedGreen)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Replay Intro Guide", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

private fun formatDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return "%02d:%02d:%02d".format(h, m, s)
}

private fun formatSpeed(bytesPerSec: Long): String {
    val b = bytesPerSec.coerceAtLeast(0L)
    return when {
        b >= 1024 * 1024 -> "%.1f MB/s".format(b / (1024.0 * 1024.0))
        b >= 1024 -> "%.1f KB/s".format(b / 1024.0)
        else -> "$b B/s"
    }
}
