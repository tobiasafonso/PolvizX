package com.example.stancetrees.ui.screens.treemap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stancetrees.domain.treemap.LayoutNode
import com.example.stancetrees.domain.treemap.TreemapHierarchyBuilder
import com.example.stancetrees.domain.treemap.TreemapLayoutEngine
import com.example.stancetrees.shared.TreeVisualData

//------------------------------------------------------------------#
//                          TreeMapView                             #
//----Responsabilidad:----------------------------------------------#
//    - Renderizar el mapa jerarquico Treemap con navegacion por    #
//      breadcrumbs sin recalcular el layout en cada frame          #
//------------------------------------------------------------------#

@Composable
fun TreeMapView(
    data: TreeVisualData,
    modifier: Modifier = Modifier,
    nodeColorStart: Color = Color(0xFFC8E6C9),
    nodeColorEnd: Color = Color(0xFFEF5350),
    maxDepthVisible: Int = 3
) {
    val rootLayout = remember(data) {
        val rootNode = TreemapHierarchyBuilder(data).build()
        TreemapLayoutEngine.computeLayout(rootNode, Rect(0f, 0f, 1f, 1f))
    }

    var breadcrumbs by remember { mutableStateOf(listOf<LayoutNode>()) }
    val currentRoot = breadcrumbs.lastOrNull() ?: rootLayout
    val activeLayout = remember(currentRoot) {
        TreemapLayoutEngine.computeLayout(currentRoot.node, Rect(0f, 0f, 1f, 1f))
    }
    val textMeasurer = rememberTextMeasurer()

    Column(modifier = modifier.fillMaxSize()) {
        TreeMapHeader(
            currentRoot = currentRoot,
            hasBreadcrumbs = breadcrumbs.isNotEmpty(),
            onBack = { breadcrumbs = breadcrumbs.dropLast(1) }
        )
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
                .pointerInput(activeLayout) {
                    detectTapGestures { tapOffset ->
                        val clicked = TreemapLayoutEngine.findClicked(
                            layout = activeLayout,
                            tapOffset = tapOffset,
                            canvasWidth = size.width.toFloat(),
                            canvasHeight = size.height.toFloat()
                        )
                        if (clicked != null && clicked.children.isNotEmpty()) {
                            breadcrumbs = breadcrumbs + clicked
                        }
                    }
                }
        ) {
            drawTreemapNode(activeLayout, 0, maxDepthVisible, nodeColorStart, nodeColorEnd, textMeasurer)
        }
    }
}

private fun DrawScope.drawTreemapNode(
    layout: LayoutNode,
    depth: Int,
    maxDepthVisible: Int,
    startColor: Color,
    endColor: Color,
    textMeasurer: TextMeasurer
) {
    if (depth > maxDepthVisible) return
    val rect = Rect(
        layout.rect.left * size.width,
        layout.rect.top * size.height,
        layout.rect.right * size.width,
        layout.rect.bottom * size.height
    ).deflate(if (depth == 0) 0f else 6f)

    if (rect.width < 5f || rect.height < 5f) return

    val fill = lerpColor(startColor, endColor, layout.node.colorValue)
    drawRect(color = fill, topLeft = rect.topLeft, size = rect.size)
    drawRect(color = Color.Black.copy(alpha = 0.2f), topLeft = rect.topLeft, size = rect.size, style = Stroke(1f))

    if (rect.width > 30f && rect.height > 20f) {
        val labelStyle = TextStyle(fontSize = 10.sp, color = Color.Black)
        val measured = textMeasurer.measure(AnnotatedString("${layout.node.id}"), labelStyle)
        if (measured.size.width < rect.width) {
            drawText(measured, topLeft = Offset(rect.left + 4f, rect.top + 4f))
        }
    }
    if (depth < maxDepthVisible && rect.width > 50f) {
        layout.children.forEach { child ->
            drawTreemapNode(child, depth + 1, maxDepthVisible, startColor, endColor, textMeasurer)
        }
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * f,
        green = start.green + (end.green - start.green) * f,
        blue = start.blue + (end.blue - start.blue) * f,
        alpha = 1f
    )
}

@Composable
private fun TreeMapHeader(currentRoot: LayoutNode, hasBreadcrumbs: Boolean, onBack: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hasBreadcrumbs) {
            Button(onClick = onBack) { Text("Back") }
            Spacer(Modifier.width(16.dp))
        }
        Text("Current Root ID: ${currentRoot.node.id} | Items: ${currentRoot.node.weight}")
    }
}
