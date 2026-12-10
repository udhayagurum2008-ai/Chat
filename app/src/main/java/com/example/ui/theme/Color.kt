package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Dark "Midnight Campus" palette
val MidnightBackground = Color(0xFF0A0E1A)
val MidnightSurface = Color(0xFF121830)
val MidnightRaised = Color(0xFF1B2344)
val MidnightOutline = Color(0xFF2A3566)
val MidnightText = Color(0xFFEAF0FF)
val MidnightMuted = Color(0xFF93A0C8)
val SignalTeal = Color(0xFF2DE2C0)
val OnSignalTeal = Color(0xFF04261F)
val SentIndigo = Color(0xFF4F5BD5)
val CampusGold = Color(0xFFFFD166)
val CampusCoral = Color(0xFFFF6B8A)
val AlertRed = Color(0xFFFF3B4E)

// Light "Campus Daylight" palette
val DaylightBackground = Color(0xFFF6F8FF)
val DaylightSurface = Color(0xFFFFFFFF)
val DaylightRaised = Color(0xFFEDF1FF)
val DaylightOutline = Color(0xFFD0D9F5)
val DaylightText = Color(0xFF141A33)
val DaylightMuted = Color(0xFF536088)
val DaylightIndigo = Color(0xFF3D4DE0)
val DaylightTeal = Color(0xFF0FB8A0)
val DaylightSentBubble = Color(0xFFE3E7FF)
val DaylightGold = Color(0xFFC98A00)
val DaylightCoral = Color(0xFFD93B60)
val DaylightAlertRed = Color(0xFFD92638)

// Curated avatar color pairs (start, end)
val AvatarGradients: List<Pair<Color, Color>> = listOf(
    Color(0xFF2DE2C0) to Color(0xFF1789B5),
    Color(0xFF4F5BD5) to Color(0xFF8364F5),
    Color(0xFFFF6B8A) to Color(0xFFFF9A62),
    Color(0xFFFFD166) to Color(0xFFF48C42),
    Color(0xFF38BDF8) to Color(0xFF4F5BD5),
    Color(0xFF34D399) to Color(0xFF059669),
    Color(0xFFA78BFA) to Color(0xFFEC4899),
    Color(0xFFF472B6) to Color(0xFF6366F1),
)

@Immutable
data class CampusExtendedColors(
    val isDark: Boolean,
    val raisedSurface: Color,
    val sentBubble: Color,
    val onSentBubble: Color,
    val receivedBubble: Color,
    val onReceivedBubble: Color,
    val signalTeal: Color,
    val indigoAccent: Color,
    val gold: Color,
    val coral: Color,
    val alertRed: Color,
    val directGreen: Color,
    val subtleGlow: Color,
    val divider: Color,
    val wallpaperDot: Color,
)

val DarkCampusExtendedColors = CampusExtendedColors(
    isDark = true,
    raisedSurface = MidnightRaised,
    sentBubble = SentIndigo,
    onSentBubble = Color.White,
    receivedBubble = MidnightRaised,
    onReceivedBubble = MidnightText,
    signalTeal = SignalTeal,
    indigoAccent = SentIndigo,
    gold = CampusGold,
    coral = CampusCoral,
    alertRed = AlertRed,
    directGreen = Color(0xFF22E58A),
    subtleGlow = SignalTeal.copy(alpha = 0.22f),
    divider = MidnightOutline.copy(alpha = 0.65f),
    wallpaperDot = MidnightOutline.copy(alpha = 0.45f),
)

val LightCampusExtendedColors = CampusExtendedColors(
    isDark = false,
    raisedSurface = DaylightRaised,
    sentBubble = DaylightSentBubble,
    onSentBubble = DaylightText,
    receivedBubble = DaylightSurface,
    onReceivedBubble = DaylightText,
    signalTeal = DaylightTeal,
    indigoAccent = DaylightIndigo,
    gold = DaylightGold,
    coral = DaylightCoral,
    alertRed = DaylightAlertRed,
    directGreen = Color(0xFF0FA968),
    subtleGlow = DaylightIndigo.copy(alpha = 0.14f),
    divider = DaylightOutline.copy(alpha = 0.75f),
    wallpaperDot = DaylightOutline.copy(alpha = 0.55f),
)

val LocalCampusColors = staticCompositionLocalOf { DarkCampusExtendedColors }
