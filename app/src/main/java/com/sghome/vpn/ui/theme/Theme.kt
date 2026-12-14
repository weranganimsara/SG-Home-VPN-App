package com.sghome.vpn.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF050811)
val BgDeepSlate = Color(0xFF0B1120)
val CardDark = Color(0xFF111827)
val NeonCyan = Color(0xFF38BDF8)
val CyanEdge = Color(0xFF67E8F9)
val NeonBlue = Color(0xFF3B82F6)
val ConnectedGreen = Color(0xFF34D399)
val WarningAmber = Color(0xFFFBBF24)
val DangerRed = Color(0xFFF87171)

val LocalIsLightMode = compositionLocalOf { false }

val TextPrimary: Color
    @Composable get() = if (LocalIsLightMode.current) Color(0xFF0F172A) else Color(0xFFF8FAFC)

val TextSecondary: Color
    @Composable get() = if (LocalIsLightMode.current) Color(0xFF475569) else Color(0xFF94A3B8)

val TextMuted: Color
    @Composable get() = if (LocalIsLightMode.current) Color(0xFF64748B) else Color(0xFF64748B)

private val DarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    secondary = NeonBlue,
    background = BgDark,
    surface = CardDark,
    onPrimary = Color(0xFF04101A),
    onBackground = Color(0xFFF8FAFC),
    onSurface = Color(0xFFF8FAFC)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    secondary = NeonBlue,
    background = Color(0xFFF1F5F9),
    surface = Color.White,
    onPrimary = Color.White,
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A)
)

@Composable
fun SGHomeVPNTheme(
    isLightMode: Boolean = false,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalIsLightMode provides isLightMode) {
        MaterialTheme(
            colorScheme = if (isLightMode) LightColorScheme else DarkColorScheme,
            content = content
        )
    }
}
