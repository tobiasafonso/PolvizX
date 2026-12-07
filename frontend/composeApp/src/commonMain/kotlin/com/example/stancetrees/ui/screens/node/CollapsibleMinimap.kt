package com.example.stancetrees.ui.screens.node

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stancetrees.shared.TreeVisualData
import com.example.stancetrees.ui.theme.AppColors
import com.example.stancetrees.ui.theme.CustomIcon
import com.example.stancetrees.ui.theme.IconType

//------------------------------------------------------------------#
//                       CollapsibleMinimap                         #
//----Responsabilidad:----------------------------------------------#
//    - Mostrar una vista panoramica colapsable del arbol global y  #
//      permitir volver al nodo seleccionado en EntryScreen         #
//------------------------------------------------------------------#

@Composable
fun CollapsibleMinimap(
    modifier: Modifier = Modifier,
    allNodesData: TreeVisualData,
    focusedNodeId: Int,
    onNodeClick: (Int) -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }
    var minimapScale by remember { mutableStateOf(0.5f) }

    Card(
        modifier = modifier.width(if (isExpanded) 200.dp else 56.dp).animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = AppColors.CardSurface.copy(alpha = 0.6f)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        elevation = CardDefaults.cardElevation(8.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = { isExpanded = !isExpanded }) {
                CustomIcon(if (isExpanded) IconType.Close else IconType.Map, color = AppColors.TextPrimary)
            }

            if (isExpanded) {
                MinimapCanvasBox(
                    allNodesData = allNodesData,
                    focusedNodeId = focusedNodeId,
                    minimapScale = minimapScale,
                    onTap = { onNodeClick(focusedNodeId) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    val transparentBtn = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
                    Button(onClick = { minimapScale /= 1.2f }, colors = transparentBtn) {
                        Text("-", color = AppColors.TextPrimary, fontSize = 24.sp)
                    }
                    Button(onClick = { minimapScale *= 1.2f }, colors = transparentBtn) {
                        Text("+", color = AppColors.TextPrimary, fontSize = 24.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimapCanvasBox(
    allNodesData: TreeVisualData,
    focusedNodeId: Int,
    minimapScale: Float,
    onTap: () -> Unit
) {
    val targetNodeIndex = remember(allNodesData, focusedNodeId) { allNodesData.ids.indexOf(focusedNodeId) }
    BoxWithConstraints(
        modifier = Modifier
            .height(150.dp)
            .fillMaxWidth()
            .padding(8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.5f))
            .pointerInput(Unit) { detectTapGestures { onTap() } }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (targetNodeIndex == -1) return@Canvas
            val targetX = allNodesData.x[targetNodeIndex]
            val targetY = allNodesData.y[targetNodeIndex]
            val tx = (size.width / 2) - (targetX * minimapScale)
            val ty = (size.height / 2) - (targetY * minimapScale)

            translate(left = tx, top = ty) {
                scale(scale = minimapScale, pivot = Offset.Zero) {
                    drawMinimapGraph(allNodesData, minimapScale, Offset(targetX, targetY))
                }
            }
        }
    }
}

private fun DrawScope.drawMinimapGraph(data: TreeVisualData, scaleFactor: Float, targetCenter: Offset) {
    for (i in 0 until data.l.size step 2) {
        val idxStart = data.l[i]
        val idxEnd = data.l[i + 1]
        drawLine(
            color = Color.White.copy(alpha = 0.2f),
            start = Offset(data.x[idxStart], data.y[idxStart]),
            end = Offset(data.x[idxEnd], data.y[idxEnd]),
            strokeWidth = 1f / scaleFactor
        )
    }
    for (i in 0 until data.count) {
        val c = data.c[i]
        val nodeColor = Color(red = 1f - c, green = c, blue = 0.5f)
        drawCircle(color = nodeColor, radius = 4f, center = Offset(data.x[i], data.y[i]))
    }
    drawCircle(color = Color.White, radius = 10f, center = targetCenter, style = Stroke(width = 3f / scaleFactor))
}
