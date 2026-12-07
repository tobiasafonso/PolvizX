package com.example.stancetrees.domain.tree

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.stancetrees.shared.TreeVisualData

//------------------------------------------------------------------#
//                       TimelineEvaluator                          #
//----Responsabilidad:----------------------------------------------#
//    - Unificar el calculo de nacimiento, crecimiento, posicion    #
//      animada, postura temporal y estadisticas por rama           #
//    - Eliminar duplicacion entre Canvas, HUD y panel de ramas     #
//------------------------------------------------------------------#

data class DynamicBranchData(
    val activeCount: Int,
    val percentage: Float,
    val avgStance: Float,
    val centroid: Offset,
    val bounds: Rect?
)

class TimelineEvaluator(
    private val data: TreeVisualData,
    val isTimelineActive: Boolean,
    val progress: Float,
    private val parentIndices: IntArray,
    private val birthProgress: FloatArray
) {
    private val positionCache = HashMap<Int, Offset>(data.count)

    val binFloor: Int = if (isTimelineActive && data.timelineLabels.isNotEmpty()) {
        progress.toInt().coerceIn(0, data.timelineLabels.size - 1)
    } else 0

    val binCeil: Int = if (isTimelineActive && data.timelineLabels.isNotEmpty()) {
        (binFloor + 1).coerceAtMost(data.timelineLabels.size - 1)
    } else 0

    val binFraction: Float = if (isTimelineActive) progress - binFloor else 0f

    fun isNodeActive(idx: Int): Boolean {
        if (!isTimelineActive) return true
        return idx in birthProgress.indices && birthProgress[idx] <= progress
    }

    fun nodeBirth(idx: Int): Float {
        return if (idx in birthProgress.indices) birthProgress[idx] else Float.MAX_VALUE
    }

    fun growthFactor(idx: Int): Float {
        if (!isTimelineActive) return 1f
        val birth = nodeBirth(idx)
        val age = progress - birth
        if (age < 0f) return 0f
        return (age / TIMELINE_GROW_DURATION).coerceIn(0f, 1f)
    }

    fun animatedPosition(idx: Int): Offset {
        positionCache[idx]?.let { return it }

        val target = Offset(data.x[idx], data.y[idx])
        val parentIdx = parentIndices.getOrElse(idx) { -1 }
        if (!isTimelineActive || parentIdx == -1) {
            positionCache[idx] = target
            return target
        }

        val parentPos = animatedPosition(parentIdx)
        val ease = FastOutSlowInEasing.transform(growthFactor(idx))
        val interpolated = Offset(
            parentPos.x + (target.x - parentPos.x) * ease,
            parentPos.y + (target.y - parentPos.y) * ease
        )
        positionCache[idx] = interpolated
        return interpolated
    }

    fun stanceValue(idx: Int): Float {
        if (!isTimelineActive || idx >= data.colorsOverTime.size) return data.c[idx]
        val floorVal = data.colorsOverTime[idx].getOrElse(binFloor) { data.c[idx] }
        val ceilVal = data.colorsOverTime[idx].getOrElse(binCeil) { data.c[idx] }
        return floorVal + (ceilVal - floorVal) * binFraction
    }

    fun binStanceForEdge(idx: Int): Float {
        if (!isTimelineActive || idx >= data.colorsOverTime.size) return data.c[idx]
        return data.colorsOverTime[idx].getOrElse(binFloor) { data.c[idx] }
    }

    fun heatmapVelocity(idx: Int): Float {
        if (!isTimelineActive || idx >= data.sizesOverTime.size) return 0f
        val sizes = data.sizesOverTime[idx]
        val velFloor = sizeDeltaAt(sizes, binFloor)
        val velCeil = sizeDeltaAt(sizes, binCeil)
        return (velFloor + (velCeil - velFloor) * binFraction).coerceIn(0f, 1f)
    }

    private fun sizeDeltaAt(sizes: List<Float>, bin: Int): Float {
        val current = sizes.getOrElse(bin) { 0f }
        val previous = if (bin > 0) sizes.getOrElse(bin - 1) { 0f } else 0f
        return current - previous
    }

    fun countActiveNodes(): Int {
        if (!isTimelineActive) return data.count
        return (0 until data.count).count { isNodeActive(it) }
    }

    // Calcula centroide, bounding box y postura media actual de cada rama principal
    fun computeDynamicBranchStats(
        branchSubtrees: Map<Int, Set<Int>>,
        idToIndex: Map<Int, Int>,
        totalActiveNodes: Int
    ): Map<Int, DynamicBranchData?> {
        return branchSubtrees.mapValues { (_, nodeIds) ->
            computeSingleBranchStats(nodeIds, idToIndex, totalActiveNodes)
        }
    }

    private fun computeSingleBranchStats(
        nodeIds: Set<Int>,
        idToIndex: Map<Int, Int>,
        totalActiveNodes: Int
    ): DynamicBranchData? {
        var sumX = 0f
        var sumY = 0f
        var sumStance = 0f
        var activeCount = 0
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE

        for (id in nodeIds) {
            val idx = idToIndex[id] ?: continue
            if (!isNodeActive(idx)) continue

            val pos = animatedPosition(idx)
            sumX += pos.x
            sumY += pos.y
            sumStance += stanceValue(idx)
            activeCount++
            if (pos.x < minX) minX = pos.x
            if (pos.x > maxX) maxX = pos.x
            if (pos.y < minY) minY = pos.y
            if (pos.y > maxY) maxY = pos.y
        }

        if (activeCount == 0) return null
        val pct = if (totalActiveNodes > 0) activeCount.toFloat() / totalActiveNodes * 100f else 0f
        return DynamicBranchData(
            activeCount = activeCount,
            percentage = pct,
            avgStance = sumStance / activeCount,
            centroid = Offset(sumX / activeCount, sumY / activeCount),
            bounds = Rect(minX, minY, maxX, maxY)
        )
    }

    companion object {
        private const val TIMELINE_GROW_DURATION = 1.5f

        // Precalcula en que ventana temporal nace cada nodo (primer tamano mayor a cero)
        fun computeBirthProgress(data: TreeVisualData): FloatArray {
            if (data.count == 0 || data.sizesOverTime.isEmpty()) return floatArrayOf()
            return FloatArray(data.count) { idx ->
                val firstBin = data.sizesOverTime[idx].indexOfFirst { it > 0f }
                if (firstBin == -1) Float.MAX_VALUE else firstBin.toFloat()
            }
        }
    }
}
