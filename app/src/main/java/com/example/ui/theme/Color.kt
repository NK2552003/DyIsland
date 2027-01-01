package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Pure Monochrome OLED Obsidian & iOS 27 Liquid Glass Palette
val MonoVoid = Color(0xFF000000)
val MonoSurface = Color(0xFF0C0C0E)
val MonoCard = Color(0xFF141417)
val MonoCardHigh = Color(0xFF1E1E22)
val MonoDockSurface = Color(0xEB141417)
val MonoHairline = Color(0xFF26262A)
val MonoBorderBright = Color(0x28FFFFFF)

val MonoWhite = Color(0xFFFFFFFF)
val MonoOffWhite = Color(0xFFF4F4F5)
val MonoSilver = Color(0xFFA1A1AA)
val MonoMuted = Color(0xFF71717A)

// Legacy aliases mapped to monochrome tokens for cohesive dark minimalism
val ObsidianVoid = MonoVoid
val ObsidianSurface = MonoSurface
val ObsidianCard = MonoCard
val ObsidianCardHigh = MonoCardHigh
val GlassStroke = MonoBorderBright

// Crisp monochrome accent & semantic live-activity accents (used sparingly inside live pill activities)
val ElectricCyan = Color(0xFFE4E4E7)      // Crisp titanium white-silver accent in monochrome mode
val ElectricCyanContainer = Color(0xFF27272A)
val LuminousIndigo = Color(0xFFA1A1AA)
val LuminousIndigoContainer = Color(0xFF202024)
val EmeraldLive = Color(0xFF34D399)       // Call answer / active charging indicator
val EmeraldLiveContainer = Color(0xFF0B2B20)
val AmberTimer = Color(0xFFFBBF24)        // Timer / flashlight indicator
val CoralCall = Color(0xFFFB7185)         // Call decline / silent indicator
val CoralCallContainer = Color(0xFF3B121B)

val PurePillBlack = Color(0xFF000000)
val TextPrimaryDark = MonoOffWhite
val TextSecondaryDark = MonoSilver
val TextMutedDark = MonoMuted

// Monochrome Light fallback tokens
val MistBackground = Color(0xFFF5F5F7)
val MistSurface = Color(0xFFFFFFFF)
val MistCard = Color(0xFFEAEAEF)
val DeepCyanLight = Color(0xFF111113)
val DeepIndigoLight = Color(0xFF3F3F46)
val TextPrimaryLight = Color(0xFF09090B)
val TextSecondaryLight = Color(0xFF52525B)
