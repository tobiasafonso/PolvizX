package com.example.stancetrees.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

//------------------------------------------------------------------#
//                            AppTheme                              #
//----Responsabilidad:----------------------------------------------#
//    - Centralizar la paleta oscura de PolvizX / StanceTrees y     #
//      evitar temas locales duplicados entre pantallas             #
//------------------------------------------------------------------#

object AppColors {
    val BackgroundStart = Color(0xFF0A0A1E)
    val BackgroundEnd = Color(0xFF03030A)
    val CanvasBackground = Color(0xFF121212)
    val CardSurface = Color(0xFF16162A)
    val DialogSurface = Color(0xFF0F0F24)
    val SurfaceDark = Color(0xFF1E1E1E)
    val SurfaceContainer = Color(0xFF2E2E3E)

    val AccentPurple = Color(0xFFBB86FC)
    val AccentTeal = Color(0xFF00E5A0)
    val AccentOrange = Color(0xFFFB923C)
    val AccentCyan = Color(0xFF00F2FE)
    val AccentWarning = Color(0xFFFBBF24)
    val HeatmapActive = Color(0xFFFF3D00)

    val StancePro = Color(0xFF00E5A0)
    val StanceNeutral = Color(0xFF94A3B8)
    val StanceAnti = Color(0xFFFF4D6A)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val ErrorRed = Color(0xFFEF5350)
}

val PolvizColorScheme = darkColorScheme(
    primary = AppColors.AccentTeal,
    secondary = AppColors.AccentPurple,
    background = AppColors.BackgroundStart,
    surface = AppColors.CardSurface,
    onPrimary = Color.Black,
    onBackground = AppColors.TextPrimary,
    onSurface = AppColors.TextPrimary,
    error = AppColors.ErrorRed
)
