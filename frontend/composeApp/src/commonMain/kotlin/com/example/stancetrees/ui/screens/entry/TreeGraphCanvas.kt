package com.example.stancetrees.ui.screens.entry

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stancetrees.domain.tree.DynamicBranchData
import com.example.stancetrees.domain.tree.StanceColorMapper
import com.example.stancetrees.domain.tree.TimelineEvaluator
import com.example.stancetrees.domain.tree.TreeGraphAnalyzer
import com.example.stancetrees.shared.BranchSummary
import com.example.stancetrees.shared.TreeVisualData
import com.example.stancetrees.state.EntryScreenController
import com.example.stancetrees.state.EntryScreenState
import com.example.stancetrees.state.ViewTransformController
import com.example.stancetrees.ui.theme.AppColors

//------------------------------------------------------------------#
//                        TreeGraphCanvas                           #
//----Responsabilidad:----------------------------------------------#
//    - Dibujar el grafo 2D de aristas y nodos con gestos de zoom   #
//      y las anotaciones espaciales de ramas principales al margen #
//------------------------------------------------------------------#

private const val NODE_RADIUS_PX = 4f
private const val NODE_ANIM_WINDOW = 0.25f

@Composable
fun TreeGraphViewport(
    state: EntryScreenState,
    data: TreeVisualData,
    nodeDepths: FloatArray,
    idToIndex: Map<Int, Int>,
    evaluator: TimelineEvaluator,
    animProgress: Float,
    viewController: ViewTransformController,
    onNavigateToNodeView: (Int) -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val connectionColor = Color.White.copy(alpha = 0.15f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(state.isInitialized) {
                if (state.isInitialized) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        viewController.applyTransformGesture(centroid, pan, zoom)
                    }
                }
            }
            .pointerInput(state.isInitialized) {
                if (state.isInitialized) {
                    detectTapGestures(
                        onTap = { tapOffset ->
                            val worldX = (tapOffset.x - state.offset.x) / state.scale
                            val worldY = (tapOffset.y - state.offset.y) / state.scale
                            state.selectedNodeId = TreeGraphAnalyzer.findClosestNode(worldX, worldY, data, state.scale)
                        },
                        onDoubleTap = { state.selectedNodeId?.let(onNavigateToNodeView) }
                    )
                }
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = state.scale
                    scaleY = state.scale
                    translationX = state.offset.x
                    translationY = state.offset.y
                    transformOrigin = TransformOrigin(0f, 0f)
                }
        ) {
            drawEdges(state, data, nodeDepths, evaluator, animProgress, connectionColor)
            drawNodes(state, data, nodeDepths, evaluator, animProgress)
            drawSelectedHighlight(state, nodeDepths, idToIndex, evaluator, animProgress)
        }
        content()
    }
}

private fun localAnimFactor(depth: Float, totalProgress: Float): Float {
    if (totalProgress >= 1f) return 1f
    return ((totalProgress - depth * (1f - NODE_ANIM_WINDOW)) / NODE_ANIM_WINDOW).coerceIn(0f, 1f)
}

private fun isIndexInActiveFilter(
    idx: Int,
    colorVal: Float,
    state: EntryScreenState,
    evaluator: TimelineEvaluator
): Boolean {
    val birth = evaluator.nodeBirth(idx)
    val colorOk = colorVal >= state.colorRange.start && colorVal <= state.colorRange.endInclusive
    val dateOk = birth >= state.dateFilterStartIdx.toFloat() && birth <= state.dateFilterEndIdx.toFloat()
    return colorOk && dateOk
}

private fun DrawScope.drawEdges(
    state: EntryScreenState,
    data: TreeVisualData,
    nodeDepths: FloatArray,
    evaluator: TimelineEvaluator,
    progress: Float,
    connectionColor: Color
) {
    for (i in 0 until data.l.size step 2) {
        val idxStart = data.l[i]
        val idxEnd = data.l[i + 1]
        val depth = if (nodeDepths.isNotEmpty()) maxOf(nodeDepths[idxStart], nodeDepths[idxEnd]) else 0f
        val localProgress = localAnimFactor(depth, progress)
        val easeEnd = FastOutSlowInEasing.transform(evaluator.growthFactor(idxEnd))
        if (localProgress <= 0f || (evaluator.isTimelineActive && easeEnd <= 0f)) continue

        val startInRange = isIndexInActiveFilter(idxStart, evaluator.binStanceForEdge(idxStart), state, evaluator)
        val endInRange = isIndexInActiveFilter(idxEnd, evaluator.binStanceForEdge(idxEnd), state, evaluator)
        val filterAlpha = if (startInRange && endInRange) 1f else 0.1f

        drawLine(
            color = connectionColor.copy(alpha = connectionColor.alpha * localProgress * easeEnd * filterAlpha),
            start = evaluator.animatedPosition(idxStart),
            end = evaluator.animatedPosition(idxEnd),
            strokeWidth = 1f / state.scale
        )
    }
}

private fun DrawScope.drawNodes(
    state: EntryScreenState,
    data: TreeVisualData,
    nodeDepths: FloatArray,
    evaluator: TimelineEvaluator,
    progress: Float
) {
    val baseRadius = NODE_RADIUS_PX / state.scale
    val hasSearch = state.highlightedNodeIds.isNotEmpty()

    for (i in 0 until data.count) {
        val depth = if (nodeDepths.isNotEmpty()) nodeDepths[i] else 0f
        val localProgress = localAnimFactor(depth, progress)
        val growth = evaluator.growthFactor(i)
        if (localProgress <= 0f || (evaluator.isTimelineActive && growth <= 0f)) continue

        val easeGrowth = FastOutSlowInEasing.transform(growth)
        val center = evaluator.animatedPosition(i)
        val stanceVal = evaluator.stanceValue(i)
        val nodeId = data.ids[i]
        val isHighlighted = nodeId in state.highlightedNodeIds
        val isSelectedOrNone = state.selectedNodeId == null || nodeId == state.selectedNodeId
        val inFilter = isIndexInActiveFilter(i, stanceVal, state, evaluator)

        val alpha = when {
            hasSearch && isHighlighted -> 1f
            hasSearch -> 0.08f
            isSelectedOrNone && inFilter -> 1f
            else -> 0.1f
        } * localProgress * easeGrowth

        val radius = baseRadius * localProgress * easeGrowth
        val baseColor = if (state.isTreeHeatmapActive) {
            StanceColorMapper.heatmapColor(evaluator.heatmapVelocity(i))
        } else {
            StanceColorMapper.colorForStance(stanceVal)
        }
        drawCircle(color = baseColor.copy(alpha = alpha), radius = radius, center = center)

        if (isHighlighted && localProgress > 0.5f) {
            drawCircle(
                color = Color.Yellow.copy(alpha = 0.9f * localProgress),
                center = center,
                radius = radius * 2f,
                style = Stroke(width = 1.5f / state.scale)
            )
        }
    }
}

private fun DrawScope.drawSelectedHighlight(
    state: EntryScreenState,
    nodeDepths: FloatArray,
    idToIndex: Map<Int, Int>,
    evaluator: TimelineEvaluator,
    progress: Float
) {
    val selectedId = state.selectedNodeId ?: return
    val idx = idToIndex[selectedId] ?: return
    val depth = if (nodeDepths.isNotEmpty()) nodeDepths[idx] else 0f
    val localProgress = localAnimFactor(depth, progress)
    val growth = evaluator.growthFactor(idx)
    if (localProgress <= 0f || (evaluator.isTimelineActive && growth <= 0f)) return

    val easeGrowth = FastOutSlowInEasing.transform(growth)
    drawCircle(
        color = Color.White.copy(alpha = localProgress),
        center = evaluator.animatedPosition(idx),
        radius = (NODE_RADIUS_PX * 2.5f) / state.scale * localProgress * easeGrowth,
        style = Stroke(width = 2f / state.scale)
    )
}

@Composable
fun BoxScope.MarginBranchAnnotations(
    state: EntryScreenState,
    viewController: ViewTransformController,
    controller: EntryScreenController,
    dynamicBranchStats: Map<Int, DynamicBranchData?>,
    screenWidthPx: Float
) {
    if (!state.showMarginAnnotations || state.branchSummaries.isEmpty()) return
    val initialScale = remember(viewController) { viewController.calculateInitialTransform().first }
    val annotationAlpha = (2f - (state.scale / initialScale)).coerceIn(0f, 1f)
    if (annotationAlpha <= 0f) return

    MarginGuidelinesCanvas(state, dynamicBranchStats, annotationAlpha)
    MarginBranchCardsOverlay(state, viewController, controller, dynamicBranchStats, screenWidthPx, annotationAlpha)
}

@Composable
private fun MarginGuidelinesCanvas(
    state: EntryScreenState,
    dynamicBranchStats: Map<Int, DynamicBranchData?>,
    alpha: Float
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        var leftCount = 0
        var rightCount = 0
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

        state.branchSummaries.forEach { branch ->
            val stats = dynamicBranchStats[branch.nodeId] ?: return@forEach
            val screenX = stats.centroid.x * state.scale + state.offset.x
            val screenY = stats.centroid.y * state.scale + state.offset.y
            val isLeft = screenX < size.width / 2f
            val sideIdx = if (isLeft) leftCount++ else rightCount++
            val labelCenterY = 100.dp.toPx() + sideIdx * 95.dp.toPx()
            val labelEndX = if (isLeft) 126.dp.toPx() else size.width - 126.dp.toPx()
            val stanceColor = StanceColorMapper.colorForStance(stats.avgStance)

            stats.bounds?.let { drawBranchBounds(it, state, stanceColor, alpha, dash) }
            drawLine(
                color = stanceColor.copy(alpha = 0.25f * alpha),
                start = Offset(labelEndX, labelCenterY),
                end = Offset(screenX, screenY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )
            drawCircle(stanceColor.copy(alpha = 0.6f * alpha), radius = 3.dp.toPx(), center = Offset(screenX, screenY))
        }
    }
}

private fun DrawScope.drawBranchBounds(
    rect: Rect,
    state: EntryScreenState,
    color: Color,
    alpha: Float,
    dash: PathEffect
) {
    val pad = 12.dp.toPx()
    val left = rect.left * state.scale + state.offset.x - pad
    val top = rect.top * state.scale + state.offset.y - pad
    val right = rect.right * state.scale + state.offset.x + pad
    val bottom = rect.bottom * state.scale + state.offset.y + pad
    val boxSize = Size(right - left, bottom - top)
    val radius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
    val borderStroke = Stroke(1.5f.dp.toPx(), pathEffect = dash)

    drawRoundRect(color.copy(alpha = 0.03f * alpha), Offset(left, top), boxSize, radius)
    drawRoundRect(color.copy(alpha = 0.25f * alpha), Offset(left, top), boxSize, radius, style = borderStroke)
}

@Composable
private fun BoxScope.MarginBranchCardsOverlay(
    state: EntryScreenState,
    viewController: ViewTransformController,
    controller: EntryScreenController,
    dynamicBranchStats: Map<Int, DynamicBranchData?>,
    screenWidthPx: Float,
    alpha: Float
) {
    var leftCount = 0
    var rightCount = 0
    state.branchSummaries.forEach { branch ->
        val stats = dynamicBranchStats[branch.nodeId] ?: return@forEach
        val isLeft = (stats.centroid.x * state.scale + state.offset.x) < screenWidthPx / 2f
        val sideIdx = if (isLeft) leftCount++ else rightCount++
        val stanceColor = StanceColorMapper.colorForStance(stats.avgStance)

        MarginBranchCard(
            branch = branch,
            percentage = stats.percentage.toInt(),
            stanceColor = stanceColor,
            alpha = alpha,
            modifier = Modifier
                .align(if (isLeft) Alignment.TopStart else Alignment.TopEnd)
                .padding(
                    start = if (isLeft) 16.dp else 0.dp,
                    end = if (!isLeft) 16.dp else 0.dp,
                    top = 80.dp + (sideIdx * 95).dp
                )
                .width(120.dp),
            onClick = { controller.openBranchDetails(branch.nodeId, viewController) }
        )
    }
}

@Composable
private fun MarginBranchCard(
    branch: BranchSummary,
    percentage: Int,
    stanceColor: Color,
    alpha: Float,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.pointerInput(branch.nodeId) { detectTapGestures(onTap = { onClick() }) },
        colors = CardDefaults.cardColors(containerColor = AppColors.SurfaceDark.copy(alpha = 0.8f * alpha)),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, stanceColor.copy(alpha = 0.3f * alpha))
    ) {
        Column(modifier = Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = branch.label,
                color = Color.White.copy(alpha = 0.9f * alpha),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                maxLines = 2,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$percentage%",
                color = stanceColor.copy(alpha = 0.9f * alpha),
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp
            )
        }
    }
}
