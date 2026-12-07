package com.example.stancetrees.ui.screens.node

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stancetrees.domain.tree.StanceColorMapper
import com.example.stancetrees.domain.tree.TreeGraphAnalyzer
import com.example.stancetrees.shared.Node
import com.example.stancetrees.shared.NodeResponse
import com.example.stancetrees.ui.theme.AppColors

//------------------------------------------------------------------#
//                       NodeHierarchyCanvas                        #
//----Responsabilidad:----------------------------------------------#
//    - Dibujar el subarbol jerarquico centrado en el nodo raiz     #
//      actual y detectar taps para navegar o inspeccionar nodos    #
//------------------------------------------------------------------#

@Composable
fun NodeHierarchyCanvas(
    response: NodeResponse,
    selectedNodeId: Int,
    verticalSpacing: Float,
    nodeSizeFactor: Float,
    maxWidth: Dp,
    onNodeClick: (Int) -> Unit
) {
    val density = LocalDensity.current
    val nodeMap = remember(response) { (listOf(response.root) + response.descendants).associateBy { it.id } }
    val levelsMap = remember(response) { TreeGraphAnalyzer.calculateHierarchyLevels(response.root.id, nodeMap) }
    val horizontalOrder = remember(response) {
        mutableListOf<Int>().also { TreeGraphAnalyzer.collectInOrder(response.root.id, nodeMap, it) }
    }
    val textMeasurer = rememberTextMeasurer()

    val baseHSpacingDp = with(density) { (100f * nodeSizeFactor).toDp() }
    val baseRadiusDp = with(density) { (45f * nodeSizeFactor).toDp() }
    val requiredWidth = (baseHSpacingDp * horizontalOrder.size) + (baseRadiusDp * 4)
    val scale = if (requiredWidth > maxWidth) (maxWidth / requiredWidth).coerceAtMost(1f) else 1f

    val hSpacing = with(density) { (baseHSpacingDp * scale).toPx() }
    val nodeRadius = with(density) { (baseRadiusDp * scale).toPx() }
    val maxLevel = (levelsMap.values.maxOrNull() ?: 0) + 1
    val canvasHeight = with(density) { (maxLevel * verticalSpacing + nodeRadius * 4).toDp() }
    val canvasWidth = with(density) { (horizontalOrder.size * hSpacing + nodeRadius * 4).toDp() }

    val positions = remember(response.root.id, scale, nodeSizeFactor) {
        computeNodePositions(nodeMap.keys, levelsMap, horizontalOrder, hSpacing, verticalSpacing, nodeRadius)
    }

    Box(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(width = canvasWidth, height = canvasHeight)
                .pointerInput(positions) {
                    detectTapGestures { tapOffset ->
                        positions.entries.firstOrNull { (_, pos) -> (tapOffset - pos).getDistance() <= nodeRadius }
                            ?.let { (nodeId, _) -> onNodeClick(nodeId) }
                    }
                }
        ) {
            drawEdges(positions, nodeMap, scale)
            drawNodes(positions, nodeMap, selectedNodeId, nodeRadius, scale, textMeasurer)
        }
    }
}

private fun computeNodePositions(
    nodeIds: Set<Int>,
    levelsMap: Map<Int, Int>,
    horizontalOrder: List<Int>,
    hSpacing: Float,
    verticalSpacing: Float,
    nodeRadius: Float
): Map<Int, Offset> {
    val indexById = horizontalOrder.withIndex().associate { (idx, id) -> id to idx }
    return nodeIds.associateWith { nodeId ->
        val level = levelsMap[nodeId] ?: 0
        val hIdx = indexById[nodeId] ?: 0
        Offset(
            x = (hIdx * hSpacing) + (hSpacing / 2f) + nodeRadius * 2f,
            y = (level * verticalSpacing) + (verticalSpacing / 2f) + nodeRadius * 2f
        )
    }
}

private fun DrawScope.drawEdges(positions: Map<Int, Offset>, nodeMap: Map<Int, Node>, scale: Float) {
    positions.forEach { (nodeId, position) ->
        val node = nodeMap[nodeId] ?: return@forEach
        listOfNotNull(node.child_left, node.child_right).forEach { childId ->
            positions[childId]?.let { childPos ->
                drawLine(Color.Gray.copy(alpha = 0.5f), start = position, end = childPos, strokeWidth = 2f * scale)
            }
        }
    }
}

private fun DrawScope.drawNodes(
    positions: Map<Int, Offset>,
    nodeMap: Map<Int, Node>,
    selectedNodeId: Int,
    nodeRadius: Float,
    scale: Float,
    textMeasurer: TextMeasurer
) {
    val fontSize = 10.sp * scale
    positions.forEach { (nodeId, position) ->
        val nodeColor = StanceColorMapper.colorForTreeNodeValue(nodeMap[nodeId]?.color)
        drawCircle(color = nodeColor, radius = nodeRadius, center = position)

        if (nodeId == selectedNodeId) {
            drawCircle(
                color = AppColors.TextPrimary,
                radius = nodeRadius + (4.dp.toPx() * scale),
                center = position,
                style = Stroke(width = 3f * scale)
            )
        }

        val measured = textMeasurer.measure(
            text = AnnotatedString("$nodeId"),
            style = TextStyle(
                color = Color.White,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        )
        drawText(measured, topLeft = position - Offset(measured.size.width / 2f, measured.size.height / 2f))
    }
}
