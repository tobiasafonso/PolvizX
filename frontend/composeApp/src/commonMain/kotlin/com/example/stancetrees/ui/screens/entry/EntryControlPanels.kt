package com.example.stancetrees.ui.screens.entry

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stancetrees.domain.tree.DynamicBranchData
import com.example.stancetrees.domain.tree.StanceColorMapper
import com.example.stancetrees.shared.TreeVisualData
import com.example.stancetrees.state.EntryScreenController
import com.example.stancetrees.state.EntryScreenState
import com.example.stancetrees.state.ViewTransformController
import com.example.stancetrees.ui.theme.AppColors
import com.example.stancetrees.ui.theme.CustomIcon
import com.example.stancetrees.ui.theme.CustomIcons
import com.example.stancetrees.ui.theme.IconType
import kotlinx.coroutines.delay

//------------------------------------------------------------------#
//                       EntryControlPanels                         #
//----Responsabilidad:----------------------------------------------#
//    - Renderizar la botonera superior izquierda (volver, filtros, #
//      ramas, timeline, heatmap, ayuda) y la busqueda ES           #
//------------------------------------------------------------------#

@Composable
fun BoxScope.LeftControlsPanel(
    state: EntryScreenState,
    data: TreeVisualData,
    viewController: ViewTransformController,
    dynamicBranchStats: Map<Int, DynamicBranchData?>,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ToolbarButtonsRow(
            state = state,
            hasTimeline = data.timelineLabels.isNotEmpty(),
            onBack = onBack
        )
        AnimatedVisibility(
            visible = state.showFilterMenu,
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically()
        ) {
            FilterMenuCard(state = state, timelineLabels = data.timelineLabels)
        }
        AnimatedVisibility(
            visible = state.showBranchPanel,
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically()
        ) {
            BranchSummaryCard(
                state = state,
                viewController = viewController,
                dynamicBranchStats = dynamicBranchStats
            )
        }
    }
}

@Composable
private fun ToolbarButtonsRow(
    state: EntryScreenState,
    hasTimeline: Boolean,
    onBack: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolbarCircleButton(active = false, icon = IconType.ArrowBack, onClick = onBack)
        ToolbarFilterButton(active = state.showFilterMenu) {
            state.showFilterMenu = !state.showFilterMenu
            if (state.showFilterMenu) state.showBranchPanel = false
        }
        ToolbarCircleButton(active = state.showBranchPanel, icon = IconType.Chart) {
            state.showBranchPanel = !state.showBranchPanel
            if (state.showBranchPanel) state.showFilterMenu = false
        }
        ToolbarCircleButton(active = state.showMarginAnnotations, icon = IconType.Tag) {
            state.showMarginAnnotations = !state.showMarginAnnotations
        }
        if (hasTimeline) {
            ToolbarCircleButton(active = state.isTimelineActive, icon = IconType.History) {
                state.isTimelineActive = !state.isTimelineActive
                if (state.isTimelineActive) {
                    state.showFilterMenu = false
                    state.showBranchPanel = false
                } else {
                    state.isPlaying = false
                    state.timelineProgress = 0f
                    state.isTreeHeatmapActive = false
                }
            }
        }
        if (state.isTimelineActive) {
            HeatmapToggleButton(active = state.isTreeHeatmapActive) {
                state.isTreeHeatmapActive = !state.isTreeHeatmapActive
            }
        }
        ToolbarCircleButton(active = state.showHelpDialog, icon = IconType.Help) {
            state.showHelpDialog = true
        }
    }
}

@Composable
private fun ToolbarCircleButton(active: Boolean, icon: IconType, onClick: () -> Unit) {
    val bg = if (active) AppColors.AccentPurple.copy(alpha = 0.2f) else AppColors.SurfaceDark.copy(alpha = 0.8f)
    IconButton(onClick = onClick, modifier = Modifier.background(bg, CircleShape).size(48.dp)) {
        CustomIcon(icon, color = if (active) Color.Yellow else Color.White)
    }
}

@Composable
private fun ToolbarFilterButton(active: Boolean, onClick: () -> Unit) {
    val bg = if (active) AppColors.AccentPurple.copy(alpha = 0.2f) else AppColors.SurfaceDark.copy(alpha = 0.8f)
    IconButton(onClick = onClick, modifier = Modifier.background(bg, CircleShape).size(48.dp)) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val strokeWidth = 2.dp.toPx()
            val y1 = size.height * 0.3f
            val y2 = size.height * 0.7f
            drawLine(Color.White, Offset(0f, y1), Offset(size.width, y1), strokeWidth, cap = StrokeCap.Round)
            drawCircle(Color.White, radius = 3.5.dp.toPx(), center = Offset(size.width * 0.3f, y1))
            drawLine(Color.White, Offset(0f, y2), Offset(size.width, y2), strokeWidth, cap = StrokeCap.Round)
            drawCircle(Color.White, radius = 3.5.dp.toPx(), center = Offset(size.width * 0.7f, y2))
        }
    }
}

@Composable
private fun HeatmapToggleButton(active: Boolean, onClick: () -> Unit) {
    val bg = if (active) AppColors.HeatmapActive.copy(alpha = 0.2f) else AppColors.SurfaceDark.copy(alpha = 0.8f)
    val tint = if (active) AppColors.HeatmapActive else Color.White
    IconButton(onClick = onClick, modifier = Modifier.background(bg, CircleShape).size(48.dp)) {
        Icon(CustomIcons.Whatshot, contentDescription = "Heatmap Mode", tint = tint, modifier = Modifier.size(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterMenuCard(state: EntryScreenState, timelineLabels: List<String>) {
    Card(
        modifier = Modifier.width(240.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.SurfaceDark.copy(alpha = 0.9f)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Range of color", color = AppColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            ColorRangeSlider(state = state)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val minLabel = "${(state.colorRange.start * 100).toInt()}%"
                val maxLabel = "${(state.colorRange.endInclusive * 100).toInt()}%"
                Text(minLabel, color = AppColors.TextPrimary.copy(alpha = 0.7f), fontSize = 10.sp)
                Text(maxLabel, color = AppColors.TextPrimary.copy(alpha = 0.7f), fontSize = 10.sp)
            }
            if (timelineLabels.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.1f), thickness = 1.dp)
                Spacer(modifier = Modifier.height(8.dp))
                DateRangeSection(state = state, timelineLabels = timelineLabels)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorRangeSlider(state: EntryScreenState) {
    val gradientBrush = remember { StanceColorMapper.stanceGradientBrush() }
    RangeSlider(
        value = state.colorRange,
        onValueChange = { state.colorRange = it },
        valueRange = 0f..1f,
        track = { sliderState ->
            Canvas(modifier = Modifier.fillMaxWidth().height(8.dp)) {
                val width = size.width
                val centerY = size.height / 2f
                val barHeight = 4.dp.toPx()
                val trackBg = Color.Gray.copy(alpha = 0.3f)
                drawLine(trackBg, Offset(0f, centerY), Offset(width, centerY), barHeight, cap = StrokeCap.Round)
                val startX = sliderState.activeRangeStart.coerceIn(0f, 1f) * width
                val endX = sliderState.activeRangeEnd.coerceIn(0f, 1f) * width
                if (endX > startX) {
                    drawLine(
                        brush = gradientBrush,
                        start = Offset(startX, centerY),
                        end = Offset(endX, centerY),
                        strokeWidth = barHeight,
                        cap = StrokeCap.Round
                    )
                }
            }
        },
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Color.Transparent,
            inactiveTrackColor = Color.Transparent
        )
    )
}

@Composable
private fun DateRangeSection(state: EntryScreenState, timelineLabels: List<String>) {
    Text("Date Range", color = AppColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    var sliderRange by remember(state.dateFilterStartIdx, state.dateFilterEndIdx) {
        mutableStateOf(state.dateFilterStartIdx.toFloat()..state.dateFilterEndIdx.toFloat())
    }
    RangeSlider(
        value = sliderRange,
        onValueChange = { range ->
            sliderRange = range
            val maxIdx = timelineLabels.size - 1
            val start = range.start.toInt().coerceIn(0, maxIdx)
            val end = range.endInclusive.toInt().coerceIn(start, maxIdx)
            state.dateFilterStartIdx = start
            state.dateFilterEndIdx = end
            state.timelineProgress = state.timelineProgress.coerceIn(start.toFloat(), end.toFloat())
        },
        valueRange = 0f..(timelineLabels.size - 1).toFloat(),
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = AppColors.AccentPurple,
            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
        )
    )
    val startDate = timelineLabels.getOrNull(state.dateFilterStartIdx)?.split(" ")?.firstOrNull() ?: ""
    val endDate = timelineLabels.getOrNull(state.dateFilterEndIdx)?.split(" ")?.firstOrNull() ?: ""
    val labelColor = AppColors.TextPrimary.copy(alpha = 0.7f)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(startDate, color = labelColor, fontSize = 9.sp, modifier = Modifier.weight(1f))
        Text(endDate, color = labelColor, fontSize = 9.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
    }
}

@Composable
private fun BranchSummaryCard(
    state: EntryScreenState,
    viewController: ViewTransformController,
    dynamicBranchStats: Map<Int, DynamicBranchData?>
) {
    Card(
        modifier = Modifier.width(260.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.SurfaceDark.copy(alpha = 0.9f)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Main Branches", color = AppColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                if (state.branchesLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.Yellow, strokeWidth = 2.dp)
                }
            }

            val activeSummaries = state.branchSummaries.filter { dynamicBranchStats[it.nodeId] != null }
            if (activeSummaries.isEmpty() && !state.branchesLoading) {
                Text("No active branches", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
            } else {
                activeSummaries.forEach { branch ->
                    val stats = dynamicBranchStats.getValue(branch.nodeId)!!
                    BranchSummaryItemRow(
                        label = branch.label,
                        nodeId = branch.nodeId,
                        isSelected = state.selectedBranchId == branch.nodeId,
                        stanceColor = StanceColorMapper.colorForStance(stats.avgStance),
                        percentage = stats.percentage.toInt(),
                        onToggle = {
                            if (state.selectedBranchId == branch.nodeId) {
                                state.selectedBranchId = null
                                state.highlightedNodeIds = emptySet()
                            } else {
                                state.selectedBranchId = branch.nodeId
                                state.highlightedNodeIds = state.branchSubtrees[branch.nodeId].orEmpty()
                                viewController.zoomToNode(branch.nodeId)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BranchSummaryItemRow(
    label: String,
    nodeId: Int,
    isSelected: Boolean,
    stanceColor: Color,
    percentage: Int,
    onToggle: () -> Unit
) {
    val rowBg = if (isSelected) stanceColor.copy(alpha = 0.15f) else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg, RoundedCornerShape(6.dp))
            .pointerInput(nodeId) { detectTapGestures(onTap = { onToggle() }) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(12.dp).background(stanceColor, CircleShape))
        Text(
            text = label,
            color = Color.White.copy(alpha = if (isSelected) 1f else 0.85f),
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text("$percentage%", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun BoxScope.TweetSearchBar(
    state: EntryScreenState,
    data: TreeVisualData,
    controller: EntryScreenController
) {
    LaunchedEffect(state.searchQuery, state.showAncestors) {
        if (state.searchQuery.isBlank()) {
            state.highlightedNodeIds = emptySet()
            return@LaunchedEffect
        }
        delay(400)
        controller.searchTweets(state.searchQuery, data)
    }

    Column(
        modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .background(AppColors.SurfaceDark.copy(alpha = 0.9f), RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { state.searchQuery = it },
                placeholder = { Text("Search tweets...", color = Color.White.copy(alpha = 0.4f), fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.width(160.dp).height(48.dp),
                textStyle = TextStyle(fontSize = 13.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    cursorColor = Color.Yellow
                )
            )
            if (state.isSearching) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.Yellow, strokeWidth = 2.dp)
            }
            if (state.searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = { state.searchQuery = ""; state.highlightedNodeIds = emptySet() },
                    modifier = Modifier.size(36.dp)
                ) { Text("✕", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp) }
            }
        }

        AnimatedVisibility(visible = state.highlightedNodeIds.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
            Row(
                modifier = Modifier
                    .background(AppColors.SurfaceDark.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Include parent nodes", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                Switch(
                    checked = state.showAncestors,
                    onCheckedChange = { state.showAncestors = it },
                    modifier = Modifier.height(20.dp),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Yellow,
                        checkedTrackColor = Color.Yellow.copy(alpha = 0.3f)
                    )
                )
            }
        }
    }
}
