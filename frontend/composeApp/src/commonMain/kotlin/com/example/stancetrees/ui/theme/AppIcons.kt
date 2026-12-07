package com.example.stancetrees.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

//------------------------------------------------------------------#
//                            AppIcons                              #
//----Responsabilidad:----------------------------------------------#
//    - Proveer los iconos vectoriales y trazados Canvas compartidos#
//      para toda la capa de Vista                                  #
//------------------------------------------------------------------#

enum class IconType { ArrowBack, Info, Close, Map, Settings, Help, Lightbulb, History, Chart, Tag }

fun Offset.rotate(degrees: Float): Offset {
    val rad = degrees * (PI / 180.0)
    return Offset(
        x = (x * cos(rad) - y * sin(rad)).toFloat(),
        y = (x * sin(rad) + y * cos(rad)).toFloat()
    )
}

@Composable
fun CustomIcon(type: IconType, color: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        when (type) {
            IconType.ArrowBack -> drawArrowBack(color, stroke)
            IconType.Info -> drawInfo(color, stroke)
            IconType.Close -> drawClose(color, stroke)
            IconType.Map -> drawMap(color, stroke)
            IconType.Settings -> drawSettings(color, stroke)
            IconType.Help -> drawHelp(color, stroke)
            IconType.Lightbulb -> drawLightbulb(color, stroke)
            IconType.History -> drawHistory(color, stroke)
            IconType.Chart -> drawChart(color)
            IconType.Tag -> drawTag(color, stroke)
        }
    }
}

private fun DrawScope.drawArrowBack(color: Color, stroke: Stroke) {
    val (w, h) = size
    val p = Path().apply {
        moveTo(w * 0.6f, h * 0.25f); lineTo(w * 0.3f, h * 0.5f); lineTo(w * 0.6f, h * 0.75f)
        moveTo(w * 0.3f, h * 0.5f); lineTo(w * 0.8f, h * 0.5f)
    }
    drawPath(p, color, style = stroke)
}

private fun DrawScope.drawInfo(color: Color, stroke: Stroke) {
    val (w, h) = size
    drawCircle(color = color, style = stroke)
    drawCircle(color = color, radius = 1.dp.toPx(), center = Offset(w / 2, h * 0.25f))
    drawLine(color, Offset(w / 2, h * 0.45f), Offset(w / 2, h * 0.75f), strokeWidth = stroke.width)
}

private fun DrawScope.drawClose(color: Color, stroke: Stroke) {
    val (w, h) = size
    val p = Path().apply {
        moveTo(w * 0.25f, h * 0.25f); lineTo(w * 0.75f, h * 0.75f)
        moveTo(w * 0.75f, h * 0.25f); lineTo(w * 0.25f, h * 0.75f)
    }
    drawPath(p, color, style = stroke)
}

private fun DrawScope.drawMap(color: Color, stroke: Stroke) {
    val (w, h) = size
    val p = Path().apply {
        moveTo(w * 0.2f, h * 0.2f); lineTo(w * 0.8f, h * 0.2f)
        lineTo(w * 0.8f, h * 0.8f); lineTo(w * 0.2f, h * 0.8f); close()
    }
    drawPath(p, color, style = stroke)
    drawLine(color, Offset(w * 0.4f, h * 0.2f), Offset(w * 0.4f, h * 0.8f), strokeWidth = 1.5.dp.toPx())
    drawLine(color, Offset(w * 0.6f, h * 0.2f), Offset(w * 0.6f, h * 0.8f), strokeWidth = 1.5.dp.toPx())
}

private fun DrawScope.drawSettings(color: Color, stroke: Stroke) {
    val (w, h) = size
    drawCircle(color, radius = w / 4, style = stroke)
    drawCircle(color, radius = w / 8, style = stroke)
    for (i in 0 until 8) {
        val angle = i * 45f
        val start = Offset(w / 2, h / 2) + Offset(w / 4, 0f).rotate(angle)
        val end = Offset(w / 2, h / 2) + Offset(w / 3, 0f).rotate(angle)
        drawLine(color, start, end, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawHelp(color: Color, stroke: Stroke) {
    val (w, h) = size
    drawCircle(color = color, style = stroke)
    val p = Path().apply {
        moveTo(w * 0.38f, h * 0.38f)
        cubicTo(w * 0.38f, h * 0.23f, w * 0.62f, h * 0.23f, w * 0.62f, h * 0.38f)
        cubicTo(w * 0.62f, h * 0.48f, w * 0.5f, h * 0.48f, w * 0.5f, h * 0.62f)
    }
    drawPath(p, color, style = stroke)
    drawCircle(color = color, radius = 1.dp.toPx(), center = Offset(w / 2, h * 0.72f))
}

private fun DrawScope.drawLightbulb(color: Color, stroke: Stroke) {
    val (w, h) = size
    val p = Path().apply {
        moveTo(w * 0.5f, h * 0.22f)
        cubicTo(w * 0.32f, h * 0.22f, w * 0.32f, h * 0.58f, w * 0.42f, h * 0.68f)
        lineTo(w * 0.42f, h * 0.78f); lineTo(w * 0.58f, h * 0.78f); lineTo(w * 0.58f, h * 0.68f)
        cubicTo(w * 0.68f, h * 0.58f, w * 0.68f, h * 0.22f, w * 0.5f, h * 0.22f)
        close()
        moveTo(w * 0.42f, h * 0.84f); lineTo(w * 0.58f, h * 0.84f)
    }
    drawPath(p, color, style = stroke)
}

private fun DrawScope.drawHistory(color: Color, stroke: Stroke) {
    val (w, h) = size
    drawCircle(color = color, style = stroke)
    drawLine(color, Offset(w / 2, h / 2), Offset(w / 2, h * 0.3f), strokeWidth = stroke.width)
    drawLine(color, Offset(w / 2, h / 2), Offset(w * 0.68f, h / 2), strokeWidth = stroke.width)
}

private fun DrawScope.drawChart(color: Color) {
    val (w, h) = size
    val sw = 1.5.dp.toPx()
    drawLine(color, Offset(w * 0.2f, h * 0.8f), Offset(w * 0.8f, h * 0.8f), strokeWidth = sw)
    drawLine(color, Offset(w * 0.2f, h * 0.2f), Offset(w * 0.2f, h * 0.8f), strokeWidth = sw)
    drawRect(color, size = Size(w * 0.12f, h * 0.3f), topLeft = Offset(w * 0.28f, h * 0.5f))
    drawRect(color, size = Size(w * 0.12f, h * 0.5f), topLeft = Offset(w * 0.46f, h * 0.3f))
    drawRect(color, size = Size(w * 0.12f, h * 0.2f), topLeft = Offset(w * 0.64f, h * 0.6f))
}

private fun DrawScope.drawTag(color: Color, stroke: Stroke) {
    val (w, h) = size
    val p = Path().apply {
        moveTo(w * 0.45f, h * 0.2f); lineTo(w * 0.8f, h * 0.2f); lineTo(w * 0.8f, h * 0.55f)
        lineTo(w * 0.5f, h * 0.85f); lineTo(w * 0.2f, h * 0.55f); close()
    }
    drawPath(p, color, style = stroke)
    drawCircle(color = color, radius = 1.5.dp.toPx(), center = Offset(w * 0.65f, h * 0.35f))
}

object CustomIcons {
    val Folder: ImageVector get() = ImageVector.Builder("Folder", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(10f, 4f); lineTo(4f, 4f); curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f)
            lineTo(2f, 18f); curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f); lineTo(20f, 20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f); lineTo(22f, 8f)
            curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f); lineTo(12f, 6f); lineTo(10f, 4f); close()
        }
    }.build()

    val PlayArrow: ImageVector get() = ImageVector.Builder("PlayArrow", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(8f, 5f); lineTo(8f, 19f); lineTo(19f, 12f); lineTo(8f, 5f); close()
        }
    }.build()

    val Download: ImageVector get() = ImageVector.Builder("Download", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(19f, 9f); lineTo(15f, 9f); lineTo(15f, 3f); lineTo(9f, 3f)
            lineTo(9f, 9f); lineTo(5f, 9f); lineTo(12f, 16f); lineTo(19f, 9f); close()
            moveTo(5f, 18f); lineTo(19f, 18f); lineTo(19f, 20f); lineTo(5f, 20f); lineTo(5f, 18f); close()
        }
    }.build()

    val Add: ImageVector get() = ImageVector.Builder("Add", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(19f, 13f); lineTo(13f, 13f); lineTo(13f, 19f); lineTo(11f, 19f)
            lineTo(11f, 13f); lineTo(5f, 13f); lineTo(5f, 11f); lineTo(11f, 11f)
            lineTo(11f, 5f); lineTo(13f, 5f); lineTo(13f, 11f); lineTo(19f, 11f); lineTo(19f, 13f); close()
        }
    }.build()

    val Person: ImageVector get() = ImageVector.Builder("Person", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 12f); curveTo(14.21f, 12f, 16f, 10.21f, 16f, 8f)
            curveTo(16f, 5.79f, 14.21f, 4f, 12f, 4f); curveTo(9.79f, 4f, 8f, 5.79f, 8f, 8f)
            curveTo(8f, 10.21f, 9.79f, 12f, 12f, 12f); close()
            moveTo(12f, 14f); curveTo(9.33f, 14f, 4f, 15.34f, 4f, 18f); lineTo(4f, 20f)
            lineTo(20f, 20f); lineTo(20f, 18f); curveTo(20f, 15.34f, 14.67f, 14f, 12f, 14f); close()
        }
    }.build()

    val Public: ImageVector get() = ImageVector.Builder("Public", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2f); curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f); curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f); close()
            moveTo(12f, 20f); curveTo(10.29f, 20f, 8.73f, 19.41f, 7.42f, 18.43f)
            curveTo(7.79f, 17.29f, 10.4f, 16.5f, 12f, 16.5f)
            curveTo(13.6f, 16.5f, 16.21f, 17.29f, 16.58f, 18.43f)
            curveTo(15.27f, 19.41f, 13.71f, 20f, 12f, 20f); close()
            moveTo(18.52f, 16.89f); curveTo(17.07f, 15.11f, 13.78f, 14.5f, 12f, 14.5f)
            curveTo(10.22f, 14.5f, 6.93f, 15.11f, 5.48f, 16.89f)
            curveTo(4.55f, 15.52f, 4f, 13.83f, 4f, 12f)
            curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f); curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
            curveTo(20f, 13.83f, 19.45f, 15.52f, 18.52f, 16.89f); close()
        }
    }.build()

    val Edit: ImageVector get() = ImageVector.Builder("Edit", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 17.25f); lineTo(3f, 21f); lineTo(6.75f, 21f)
            lineTo(17.81f, 9.94f); lineTo(14.06f, 6.19f); lineTo(3f, 17.25f); close()
            moveTo(20.71f, 7.04f); curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
            lineTo(18.37f, 3.29f); curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
            lineTo(15.13f, 5.12f); lineTo(18.88f, 8.87f); lineTo(20.71f, 7.04f); close()
        }
    }.build()

    val Pause: ImageVector get() = ImageVector.Builder("Pause", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(6f, 19f); lineTo(10f, 19f); lineTo(10f, 5f); lineTo(6f, 5f); close()
            moveTo(14f, 5f); lineTo(14f, 19f); lineTo(18f, 19f); lineTo(18f, 5f); close()
        }
    }.build()

    val History: ImageVector get() = ImageVector.Builder("History", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(13f, 3f); curveTo(8.03f, 3f, 4f, 7.03f, 4f, 12f); lineTo(1f, 12f)
            lineTo(4.89f, 15.89f); lineTo(5f, 16f); lineTo(9f, 12f); lineTo(6f, 12f)
            curveTo(6f, 8.13f, 9.13f, 5f, 13f, 5f); curveTo(16.87f, 5f, 20f, 8.13f, 20f, 12f)
            curveTo(20f, 15.87f, 16.87f, 19f, 13f, 19f)
            curveTo(11.07f, 19f, 9.32f, 18.21f, 8.06f, 16.94f); lineTo(6.64f, 18.36f)
            curveTo(8.27f, 19.99f, 10.51f, 21f, 13f, 21f)
            curveTo(17.97f, 21f, 22f, 16.97f, 22f, 12f)
            curveTo(22f, 7.03f, 17.97f, 3f, 13f, 3f); close()
            moveTo(12.5f, 7f); lineTo(12.5f, 13f); lineTo(17.25f, 15.85f)
            lineTo(18f, 14.63f); lineTo(13.75f, 12.13f); lineTo(13.75f, 7f); close()
        }
    }.build()

    val Whatshot: ImageVector get() = ImageVector.Builder("Whatshot", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2.5f); curveTo(13f, 5f, 14f, 7.4f, 16f, 9f)
            curveTo(18f, 10.6f, 19f, 12.5f, 19f, 14.5f)
            curveTo(19f, 18.36f, 15.87f, 21.5f, 12f, 21.5f)
            curveTo(8.13f, 21.5f, 5f, 18.36f, 5f, 14.5f)
            curveTo(5f, 12.2f, 5.82f, 10.3f, 8f, 8.2f)
            curveTo(10.22f, 6.05f, 11.07f, 4.14f, 12f, 2.5f); close()
            moveTo(12f, 19.5f); curveTo(14.49f, 19.5f, 16.5f, 17.49f, 16.5f, 15f)
            curveTo(16.5f, 13f, 15f, 11.5f, 13.5f, 10f)
            curveTo(12.5f, 9f, 11.8f, 7.8f, 11.5f, 6.5f)
            curveTo(11f, 8.2f, 10f, 9.7f, 9f, 11f); curveTo(8f, 12.3f, 7.5f, 13.5f, 7.5f, 15f)
            curveTo(7.5f, 17.49f, 9.51f, 19.5f, 12f, 19.5f); close()
        }
    }.build()
}
