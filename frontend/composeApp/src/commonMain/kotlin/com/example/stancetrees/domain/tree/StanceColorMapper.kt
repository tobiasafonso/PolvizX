package com.example.stancetrees.domain.tree

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

//------------------------------------------------------------------#
//                        StanceColorMapper                         #
//----Responsabilidad:----------------------------------------------#
//    - Convertir valores de postura y mapa de calor a colores      #
//------------------------------------------------------------------#

object StanceColorMapper {

    val ProColor = Color(0xFF00E5A0)
    val NeutralColor = Color(0xFF94A3B8)
    val AntiColor = Color(0xFFFF4D6A)
    val HeatmapStops = listOf(Color(0xFF2C3E50), Color(0xFFFFD700), Color(0xFFFF007F))

    // Convierte postura en [0.0..1.0] a color: Rojo (Anti) -> Amarillo (Neutral) -> Verde (Pro)
    fun colorForStance(value: Float): Color {
        val v = value.coerceIn(0f, 1f)
        val red = if (v <= 0.5f) 1f else 1f - ((v - 0.5f) * 2f)
        val green = if (v <= 0.5f) v * 2f else 1f
        return Color(red = red, green = green, blue = 0.05f)
    }

    fun stanceGradientBrush(): Brush {
        return Brush.horizontalGradient(
            colors = listOf(colorForStance(0f), colorForStance(0.5f), colorForStance(1f))
        )
    }

    // Mapea la escala del backend (2.0 = Pro, 1.0 = Neutral, 0.0 = Anti) a color de UI
    fun colorForNumericStance(stance: Double?): Color = when {
        stance == null -> NeutralColor
        stance >= 1.5 -> ProColor
        stance <= 0.5 -> AntiColor
        else -> NeutralColor
    }

    // Mapea el color de un nodo en NodeView (0.0 Anti -> 0.5 Amarillo -> 1.0 Pro)
    fun colorForTreeNodeValue(colorValue: Double?): Color {
        val v = colorValue?.toFloat()?.coerceIn(0f, 1f) ?: return Color.Gray
        return if (v <= 0.5f) {
            Color(red = 1f, green = v * 2f, blue = 0f)
        } else {
            Color(red = 1f - ((v - 0.5f) * 2f), green = 1f, blue = 0f)
        }
    }

    // Convierte la velocidad de crecimiento temporal en color de mapa de calor
    fun heatmapColor(velocity: Float): Color {
        val boosted = (velocity * 3.5f).coerceIn(0f, 1f)
        return if (boosted < 0.5f) {
            val t = boosted * 2f
            Color(
                red = 0.17f + t * (1.0f - 0.17f),
                green = 0.24f + t * (0.84f - 0.24f),
                blue = 0.31f + t * (0.0f - 0.31f),
                alpha = 1.0f
            )
        } else {
            val t = (boosted - 0.5f) * 2f
            Color(
                red = 1.0f,
                green = 0.84f + t * (0.0f - 0.84f),
                blue = t * 0.5f,
                alpha = 1.0f
            )
        }
    }
}
