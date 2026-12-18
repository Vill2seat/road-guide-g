package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Brand & Figma Design System Tokens
val BrandSignalLime = Color(0xFF92FF5F)
val BrandMoveGreenDark = Color(0xFF0F3B27)
val BrandMoveGreenCard = Color(0xFF15432E)
val BrandMoveGreenCardLight = Color(0xFF1D5239)
val BrandSoftWhite = Color(0xFFF7F9F7)
val BrandOrange = Color(0xFFFF7036)
val BrandIce = Color(0xFFBFF2F0)
val BrandMint = Color(0xFFCFF1D2)

// Figma Light Theme Exact Tokens
val FigmaPrimaryGreen = Color(0xFF157347)      // Titles, active icons, accents
val FigmaMintContainer = Color(0xFFE7F4E8)     // Highlighted Air Quality row, summary cards, active nav pill
val FigmaMintSelected = Color(0xFFD2ECD5)      // Active segment pill (Today)
val FigmaMintSegmentBg = Color(0xFFECF6ED)     // Segmented bar track
val FigmaDividerColor = Color(0xFFE3ECE6)      // Subtle row & nav dividers
val FigmaCanvasBg = Color(0xFFF6F8F7)          // Screen background
val FigmaCardSurface = Color(0xFFFFFFFF)       // Elevated white cards
val FigmaSubtleCard = Color(0xFFF4F7F5)        // Collapsed weather pill card
val FigmaTextPrimary = Color(0xFF1A2922)       // Crisp dark slate-green text
val FigmaTextSecondary = Color(0xFF5D6F66)     // Muted captions & subtitles
val FigmaHandleColor = Color(0xFF8C9E95)       // Sheet drag handle

// Activity Chart Palette (from Activity Figma)
val ActivityWalkGreen = Color(0xFF28A766)
val ActivityRunBlue = Color(0xFF6BBFF8)
val ActivityCycleAmber = Color(0xFFF5A623)
val ActivityOtherGrey = Color(0xFFBCC5CC)

// Compatibility alias for existing screens
val PastelMintPrimary = FigmaPrimaryGreen

// Theme semantic tokens for Light Theme:
val LightBackground = FigmaCanvasBg
val LightSurface = FigmaCardSurface
val LightSurfaceTranslucent = Color(0xF5FFFFFF)
val LightSurfaceVariant = FigmaMintContainer
val LightTextPrimary = FigmaTextPrimary
val LightTextSecondary = FigmaTextSecondary
val LightTextMuted = Color(0xFF75877E)
val LightOutline = FigmaDividerColor

// Theme semantic tokens for Dark Theme:
val DarkBackground = Color(0xFF0F3B27)
val DarkSurface = Color(0xFF15432E)
val DarkSurfaceTranslucent = Color(0xF215432E)
val DarkSurfaceVariant = Color(0xFF1C5239)
val DarkTextPrimary = Color(0xFFF7F9F7)
val DarkTextSecondary = Color(0xFFBFE0CF)
val DarkTextMuted = Color(0xFF86AC97)
val DarkOutline = Color(0xFF246144)

// Exposure Score classification:
val ExposureLow = Color(0xFF28A745)
val ExposureLowContainer = FigmaMintContainer
val ExposureModerate = Color(0xFFE89824)
val ExposureModerateContainer = Color(0xFFFFF2DC)
val ExposureHigh = Color(0xFFFF7036)
val ExposureHighContainer = Color(0xFFFFE5DC)
val ExposureVeryHigh = Color(0xFFD32F2F)
