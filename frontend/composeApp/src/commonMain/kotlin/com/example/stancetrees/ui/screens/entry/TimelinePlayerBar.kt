package com.example.stancetrees.ui.screens.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stancetrees.shared.TreeVisualData
import com.example.stancetrees.state.EntryScreenState
import com.example.stancetrees.ui.theme.AppColors
import com.example.stancetrees.ui.theme.CustomIcon
import com.example.stancetrees.ui.theme.CustomIcons
import com.example.stancetrees.ui.theme.IconType
import kotlinx.coroutines.delay

//------------------------------------------------------------------#
//                       TimelinePlayerBar                          #
//----Responsabilidad:----------------------------------------------#
//    - Reproducir y controlar la linea de tiempo evolutiva del     #
//      arbol junto con el histograma de densidad temporal          #
//------------------------------------------------------------------#

@Composable
fun BoxScope.TimelinePlayerBar(state: EntryScreenState, data: TreeVisualData) {
    if (!state.isTimelineActive || data.timelineLabels.isEmpty()) return

    val currentBin = state.timelineProgress.toInt().coerceIn(0, data.timelineLabels.size - 1)
    val currentDateLabel = data.timelineLabels.getOrNull(currentBin) ?: ""

    LaunchedEffect(state.isPlaying) {
        while (state.isPlaying) {
            delay(200)
            val nextVal = state.timelineProgress + 0.2f
            if (nextVal >= state.dateFilterEndIdx.toFloat()) {
                state.timelineProgress = state.dateFilterStartIdx.toFloat()
                state.isPlaying = false
            } else {
                state.timelineProgress = nextVal
            }
        }
    }

    Card(
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).width(500.dp).height(80.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.SurfaceDark.copy(alpha = 0.9f)),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            IconButton(
                onClick = { state.isPlaying = !state.isPlaying },
                modifier = Modifier.background(AppColors.AccentPurple, CircleShape).size(40.dp)
            ) {
                Icon(
                    imageVector = if (state.isPlaying) CustomIcons.Pause else CustomIcons.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    tint = Color.Black,
                    modifier = Modifier.size(20.dp)
                )
            }

            TimelineSliderColumn(
                state = state,
                data = data,
                currentDateLabel = currentDateLabel,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = { state.isTimelineActive = false; state.isPlaying = false; state.timelineProgress = 0f },
                modifier = Modifier.background(Color.White.copy(alpha = 0.08f), CircleShape).size(36.dp)
            ) {
                CustomIcon(IconType.Close, color = Color.White, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun TimelineSliderColumn(
    state: EntryScreenState,
    data: TreeVisualData,
    currentDateLabel: String,
    modifier: Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.Center) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(CustomIcons.History, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
                Text(
                    text = "Time Evolution",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(currentDateLabel, color = Color.Yellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }

        Box(modifier = Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.Center) {
            val visibleDensities = remember(data.densities, state.dateFilterStartIdx, state.dateFilterEndIdx) {
                if (data.densities.isEmpty()) emptyList()
                else {
                    val start = state.dateFilterStartIdx.coerceIn(0, data.densities.size - 1)
                    val end = state.dateFilterEndIdx.coerceIn(start, data.densities.size)
                    data.densities.subList(start, end)
                }
            }
            val rangeLength = (state.dateFilterEndIdx - state.dateFilterStartIdx).coerceAtLeast(1)
            val rawDelta = state.timelineProgress - state.dateFilterStartIdx
            val relativeProgress = rawDelta.coerceIn(0f, rangeLength.toFloat())

            WaveformBackground(
                progress = relativeProgress,
                maxProgress = rangeLength.toFloat(),
                densities = visibleDensities,
                modifier = Modifier.fillMaxWidth().height(26.dp)
            )
            Slider(
                value = state.timelineProgress,
                onValueChange = { state.timelineProgress = it; state.isPlaying = false },
                valueRange = state.dateFilterStartIdx.toFloat()..state.dateFilterEndIdx.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun WaveformBackground(
    progress: Float,
    maxProgress: Float,
    densities: List<Float>,
    modifier: Modifier = Modifier
) {
    val activeColor = AppColors.AccentPurple
    val inactiveColor = Color.White.copy(alpha = 0.2f)
    val barDensities = remember(densities, maxProgress) {
        densities.ifEmpty { List(maxOf(1, maxProgress.toInt())) { 0.5f } }
    }

    Canvas(modifier = modifier) {
        if (barDensities.isEmpty()) return@Canvas
        val barCount = barDensities.size
        val spacing = 2.dp.toPx()
        val barWidth = (size.width - spacing * (barCount - 1)) / barCount
        val minBarHeight = 4.dp.toPx()

        for (i in 0 until barCount) {
            val barHeight = minBarHeight + (size.height - minBarHeight) * barDensities[i]
            val left = i * (barWidth + spacing)
            val top = (size.height - barHeight) / 2f
            val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            val path = Path().apply {
                addRoundRect(RoundRect(left, top, left + barWidth, top + barHeight, corner))
            }
            clipPath(path) {
                val startProg = i.toFloat()
                val endProg = (i + 1).toFloat()
                when {
                    progress >= endProg -> drawRect(activeColor)
                    progress <= startProg -> drawRect(inactiveColor)
                    else -> {
                        val activeW = barWidth * (progress - startProg)
                        val remainingW = barWidth - activeW
                        if (activeW > 0f) drawRect(activeColor, Offset(left, top), Size(activeW, barHeight))
                        if (remainingW > 0f) {
                            drawRect(inactiveColor, Offset(left + activeW, top), Size(remainingW, barHeight))
                        }
                    }
                }
            }
        }
    }
}
