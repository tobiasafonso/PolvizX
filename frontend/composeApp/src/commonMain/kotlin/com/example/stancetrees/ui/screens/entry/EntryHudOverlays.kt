package com.example.stancetrees.ui.screens.entry

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stancetrees.domain.tree.StanceColorMapper
import com.example.stancetrees.domain.tree.TimelineEvaluator
import com.example.stancetrees.domain.tree.TreeGraphAnalyzer
import com.example.stancetrees.platform.GlobeWebView
import com.example.stancetrees.shared.TreeVisualData
import com.example.stancetrees.ui.components.SegmentedStanceBar
import com.example.stancetrees.ui.theme.AppColors
import com.example.stancetrees.ui.theme.CustomIcon
import com.example.stancetrees.ui.theme.CustomIcons
import com.example.stancetrees.ui.theme.IconType

//------------------------------------------------------------------#
//                        EntryHudOverlays                          #
//----Responsabilidad:----------------------------------------------#
//    - Renderizar los indicadores HUD sobre el grafo (distribucion #
//      global, leyenda, tarjeta de nodo, zoom y modal 3D)          #
//------------------------------------------------------------------#

@Composable
fun BoxScope.SelectedNodeCard(selectedNodeId: Int?, onNavigateToNodeView: (Int) -> Unit) {
    AnimatedVisibility(
        visible = selectedNodeId != null,
        modifier = Modifier.align(Alignment.TopCenter),
        enter = fadeIn() + slideInVertically(),
        exit = fadeOut() + slideOutVertically()
    ) {
        Card(
            modifier = Modifier.padding(top = 50.dp),
            colors = CardDefaults.cardColors(containerColor = AppColors.SurfaceDark.copy(alpha = 0.8f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "ID: ${selectedNodeId ?: ""}",
                    color = AppColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Button(
                    onClick = { selectedNodeId?.let(onNavigateToNodeView) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.AccentPurple,
                        contentColor = Color.Black
                    )
                ) { Text("Go to Tree") }
            }
        }
    }
}

@Composable
fun BoxScope.ZoomControlsColumn(
    isInitialized: Boolean,
    onZoomIn: () -> Unit,
    onReset: () -> Unit,
    onZoomOut: () -> Unit,
    onOpenGlobe: () -> Unit
) {
    Column(
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ZoomButton(text = "+", icon = null, enabled = isInitialized, onClick = onZoomIn)
        ZoomButton(text = "R", icon = null, enabled = isInitialized, onClick = onReset)
        ZoomButton(text = "-", icon = null, enabled = isInitialized, onClick = onZoomOut)
        ZoomButton(text = null, icon = CustomIcons.Public, enabled = true, onClick = onOpenGlobe)
    }
}

@Composable
private fun ZoomButton(text: String?, icon: ImageVector?, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = AppColors.SurfaceDark,
            contentColor = AppColors.TextPrimary
        ),
        shape = CircleShape,
        modifier = Modifier.size(56.dp),
        elevation = ButtonDefaults.buttonElevation(8.dp),
        contentPadding = PaddingValues(0.dp)
    ) {
        when {
            icon != null -> Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = AppColors.TextPrimary
            )
            text != null -> Text(text = text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun GlobalStanceCard(
    data: TreeVisualData,
    evaluator: TimelineEvaluator,
    modifier: Modifier = Modifier
) {
    if (data.count == 0) return
    val distribution = remember(data, evaluator.isTimelineActive, evaluator.progress) {
        TreeGraphAnalyzer.calculateGlobalStance(data, evaluator)
    }

    Card(
        modifier = modifier.width(340.dp).padding(8.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.SurfaceDark.copy(alpha = 0.9f)),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = data.title.ifEmpty { "Global Conversation Stance" },
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("${distribution.totalNodes} topics analyzed", color = Color.Gray, fontSize = 9.sp)
            }
            SegmentedStanceBar(distribution.proPct, distribution.neuPct, distribution.antiPct)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDotLabel(AppColors.StancePro, "Pro (${distribution.proPct}%)")
                LegendDotLabel(AppColors.StanceNeutral, "Neutral (${distribution.neuPct}%)")
                LegendDotLabel(AppColors.StanceAnti, "Anti (${distribution.antiPct}%)")
            }
        }
    }
}

@Composable
private fun LegendDotLabel(color: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text(label, color = Color.White.copy(alpha = 0.7f), fontSize = 9.sp)
    }
}

@Composable
fun ColorScaleLegend(
    isHeatmapActive: Boolean,
    modifier: Modifier = Modifier
) {
    val gradientBrush = remember(isHeatmapActive) {
        if (isHeatmapActive) Brush.horizontalGradient(StanceColorMapper.HeatmapStops)
        else StanceColorMapper.stanceGradientBrush()
    }
    val legendTitle = if (isHeatmapActive) "Heatmap" else "Color Legend"

    Card(
        modifier = modifier.width(160.dp).padding(8.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.SurfaceDark.copy(alpha = 0.85f)),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(legendTitle, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(gradientBrush))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val labels = if (isHeatmapActive) listOf("Inactive", "Active") else listOf("Anti", "Neutral", "Pro")
                labels.forEach { Text(it, color = Color.White.copy(alpha = 0.6f), fontSize = 8.sp) }
            }
        }
    }
}

@Composable
fun GlobeWebViewModal(visible: Boolean, globeUrl: String, onDismiss: () -> Unit) {
    AnimatedVisibility(visible = visible, modifier = Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .pointerInput(Unit) { detectTapGestures {} },
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .fillMaxHeight(0.85f)
                    .widthIn(max = 1100.dp)
                    .heightIn(max = 800.dp),
                colors = CardDefaults.cardColors(containerColor = AppColors.SurfaceDark.copy(alpha = 0.95f)),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "3D Stance Globe",
                            color = AppColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.background(Color.White.copy(alpha = 0.08f), CircleShape).size(36.dp)
                        ) {
                            CustomIcon(IconType.Close, color = Color.White)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f)))
                    Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black)) {
                        if (globeUrl.isNotEmpty()) GlobeWebView(url = globeUrl, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}
