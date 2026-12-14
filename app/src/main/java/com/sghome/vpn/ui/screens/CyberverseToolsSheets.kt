package com.sghome.vpn.ui.screens

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sghome.vpn.data.ApiClient
import com.sghome.vpn.data.NetworkInspector
import com.sghome.vpn.model.AppSettings
import com.sghome.vpn.model.UserConfig
import com.sghome.vpn.ui.components.LiquidGlassCard
import com.sghome.vpn.ui.components.NetworkRadarCanvas
import com.sghome.vpn.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityCenterSheet(
    isConnected: Boolean,
    activeProtocol: String,
    totalVpnBytes: Long,
    settings: AppSettings,
    bypassCount: Int,
    onUpdateSettings: (AppSettings) -> Unit,
    onOpenSplitTunnel: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var publicIp by remember { mutableStateOf("Tap Check") }
    var checkingIp by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        checkingIp = true
        publicIp = NetworkInspector.fetchPublicIp()
        checkingIp = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF0A1120)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("VPN Security Center", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)

            // 1. Tunnel & Public IP Status
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                accentBorder = if (isConnected) ConnectedGreen else NeonCyan
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("PUBLIC IP ADDRESS", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (checkingIp) "Checking..." else publicIp,
                                color = if (isConnected) ConnectedGreen else NeonCyan,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    checkingIp = true
                                    publicIp = NetworkInspector.fetchPublicIp()
                                    checkingIp = false
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Check IP", color = NeonCyan, fontSize = 12.sp)
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("TUNNEL STATUS", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (isConnected) "ACTIVE ($activeProtocol • tun0)" else "DISCONNECTED",
                                color = if (isConnected) ConnectedGreen else TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("TOTAL DATA", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(formatBytesTotal(totalVpnBytes), color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // 2. DNS Privacy Lab
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DNS PRIVACY LAB (TCP OVER TUNNEL)", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    val dnsOptions = listOf(
                        "1.1.1.1" to "Cloudflare (1.1.1.1)",
                        "8.8.8.8" to "Google (8.8.8.8)",
                        "9.9.9.9" to "Quad9 (9.9.9.9)"
                    )
                    dnsOptions.forEach { (ip, label) ->
                        val active = settings.dnsIp == ip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) NeonCyan.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f))
                                .clickable { onUpdateSettings(settings.copy(dnsIp = ip)) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, color = if (active) NeonCyan else TextPrimary, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                            if (active) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text("Reconnect VPN to apply DNS changes.", color = TextMuted, fontSize = 11.sp)
                }
            }

            // 3. Split Tunneling & Smart Reconnect
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, onClick = onOpenSplitTunnel) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CallSplit, contentDescription = null, tint = NeonCyan)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Split Tunneling (App Bypass)", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text("$bypassCount apps bypassing VPN tunnel", color = TextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextSecondary)
                }
            }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Smart Reconnect", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text("Keep session priority & quick recovery ready", color = TextSecondary, fontSize = 12.sp)
                    }
                    Switch(
                        checked = settings.smartReconnect,
                        onCheckedChange = { onUpdateSettings(settings.copy(smartReconnect = it)) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitTunnelSheet(
    bypassPackages: Set<String>,
    onTogglePackage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    val apps = remember {
        val pm = context.packageManager
        pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != context.packageName }
            .map { it.packageName to pm.getApplicationLabel(it).toString() }
            .sortedBy { it.second.lowercase() }
    }
    val filtered = remember(apps, search) {
        apps.filter { search.isBlank() || it.second.contains(search, ignoreCase = true) || it.first.contains(search, ignoreCase = true) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF0A1120)) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Split Tunneling (Bypass VPN)", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Selected apps connect directly without VPN", color = TextSecondary, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search installed apps...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.first }) { (pkg, label) ->
                    val bypassed = bypassPackages.contains(pkg)
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 14.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, color = TextPrimary, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(pkg, color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Switch(checked = bypassed, onCheckedChange = { onTogglePackage(pkg) })
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerExplorerSheet(
    allConfigs: List<UserConfig>,
    favoriteIds: Set<String>,
    selectedConfig: UserConfig?,
    isConnected: Boolean,
    onSelect: (UserConfig) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pingMap by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var pinging by remember { mutableStateOf(false) }

    fun pingAll() {
        scope.launch {
            pinging = true
            val map = mutableMapOf<String, Int>()
            for (cfg in allConfigs) {
                val uri = try { Uri.parse(cfg.vlessConfig.trim()) } catch (_: Exception) { null }
                val host = uri?.host
                val port = if ((uri?.port ?: -1) > 0) uri!!.port else 443
                map[cfg.orderId] = if (!host.isNullOrBlank()) ApiClient.measurePingMs(host, port) else -1
            }
            pingMap = map
            pinging = false
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF0A1120)) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Global Server Explorer", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { pingAll() }, enabled = !pinging && allConfigs.isNotEmpty(), shape = RoundedCornerShape(12.dp)) {
                    Text(if (pinging) "Pinging..." else "Ping All", color = NeonCyan, fontSize = 12.sp)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp),
                    contentAlignment = Alignment.Center
                ) {
                    NetworkRadarCanvas(
                        isConnected = isConnected,
                        nodeCount = allConfigs.size,
                        modifier = Modifier.size(116.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            val sorted = remember(allConfigs, favoriteIds) {
                allConfigs.sortedByDescending { favoriteIds.contains(it.orderId) }
            }
            LazyColumn(modifier = Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sorted, key = { it.orderId }) { cfg ->
                    val isSelected = cfg.orderId == selectedConfig?.orderId
                    val isFav = favoriteIds.contains(cfg.orderId)
                    val latency = pingMap[cfg.orderId]
                    val hostLabel = remember(cfg.vlessConfig) {
                        try { Uri.parse(cfg.vlessConfig.trim()).host ?: cfg.protocol } catch (_: Exception) { cfg.protocol }
                    }
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 16.dp,
                        accentBorder = if (isSelected) NeonCyan else null,
                        onClick = { onSelect(cfg) }
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onToggleFavorite(cfg.orderId) }, modifier = Modifier.size(30.dp)) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isFav) WarningAmber else TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cfg.network, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${cfg.protocol} • $hostLabel", color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (latency != null) {
                                Text(
                                    text = if (latency > 0) "${latency}ms" else "ERR",
                                    color = if (latency in 1..150) ConnectedGreen else if (latency > 150) WarningAmber else DangerRed,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            if (isSelected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

private fun formatBytesTotal(bytes: Long): String {
    val b = bytes.coerceAtLeast(0L)
    return when {
        b >= 1024L * 1024L * 1024L -> "%.2f GB".format(b / (1024.0 * 1024.0 * 1024.0))
        b >= 1024L * 1024L -> "%.1f MB".format(b / (1024.0 * 1024.0))
        b >= 1024L -> "%.1f KB".format(b / 1024.0)
        else -> "$b B"
    }
}
