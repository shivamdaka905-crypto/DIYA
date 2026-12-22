package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Luxury Porcelain White + 24K Champagne Gold + Royal Obsidian Palette
val DiyaBackground = Color(0xFFFBF9F5)       // Warm pearl porcelain canvas
val DiyaSurface = Color(0xFFFFFFFF)          // Crisp pure white bubble/card surface
val DiyaSurfaceGlass = Color(0xE8FFFFFF)     // Translucent frosted white glass overlay
val DiyaSurfaceRaised = Color(0xFFF4EFE5)    // Champagne ivory tint
val DiyaSurfacePressed = Color(0xFFE9E0D0)   // Warm sand pressed state

// Complementary Luxury Accent: Royal Obsidian Charcoal
val DiyaObsidian = Color(0xFF171920)         // Deep obsidian ink / contrast cards & user bubbles
val DiyaObsidianSoft = Color(0xFF242834)     // Soft charcoal accent surface
val DiyaOnObsidian = Color(0xFFFDFBF6)       // Warm pearl white text on obsidian

// Warm Hairline Borders & Dividers
val DiyaBorder = Color(0xFFE7DEC9)           // Soft warm champagne hairline
val DiyaBorderStrong = Color(0xFFD4C4A6)     // Richer warm border
val DiyaDividerColor = Color(0xFFEDE6D8)     // Subtle inset divider

// Typography Colors (WCAG AA compliant on porcelain white & pure white)
val DiyaTextPrimary = Color(0xFF171920)      // Crisp obsidian ink
val DiyaTextSecondary = Color(0xFF555A67)    // Refined warm slate
val DiyaTextTertiary = Color(0xFF818694)     // Subtle stone gray

// Primary Accent: 24K Burnished & Champagne Gold
val DiyaGold = Color(0xFFBA841D)             // Burnished 24K gold (primary buttons, icons, switches)
val DiyaGoldBright = Color(0xFFE6BA52)       // Luminous champagne gold (highlights, halos, gradients)
val DiyaGoldDeep = Color(0xFF94640E)         // Antique deep gold (crisp text on white)
val DiyaGoldTint = Color(0xFFFFF5DD)         // Soft champagne wash
val DiyaGoldBorder = Color(0xFFE4C26E)       // Metallic gold hairline border
val DiyaOnGold = Color(0xFFFFFFFF)           // Clean white text on burnished gold buttons
val DiyaShadowWarm = Color(0x1F8F6B24)       // Warm golden ambient shadow tint

// Status Colors (Semantic status only)
val DiyaSuccess = Color(0xFF118757)
val DiyaSuccessTint = Color(0xFFE6F6EE)
val DiyaError = Color(0xFFC72F37)
val DiyaErrorTint = Color(0xFFFCECED)

// Scrim
val DiyaScrim = Color(0x66171920)

// Backward-compatible semantic aliases pointing to unified Porcelain Gold tokens
val DiyaVoid = DiyaBackground
val DiyaSurfaceElevated = DiyaSurfaceRaised
val DiyaSurfaceHigh = DiyaSurfacePressed
val DiyaAmber = DiyaGold
val DiyaAmberDeep = DiyaGoldDeep
val DiyaOnAmber = DiyaOnGold
val DiyaCyan = DiyaGold
val DiyaCyanDeep = DiyaSurfaceRaised
val DiyaOnCyan = DiyaOnGold
val DiyaEmerald = DiyaSuccess
val DiyaRose = DiyaError
val DiyaOutline = DiyaBorder
