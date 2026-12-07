package com.example.stancetrees.domain.treemap

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.stancetrees.shared.TreeVisualData

//------------------------------------------------------------------#
//                         TreemapEngine                            #
//----Responsabilidad:----------------------------------------------#
//    - Construir la jerarquia ponderada del arbol y calcular los   #
//      rectangulos proporcionales del diagrama Treemap 2D          #
//------------------------------------------------------------------#

data class TreemapNode(
    val index: Int,
    val id: Int,
    val colorValue: Float,
    val children: List<TreemapNode>,
    val weight: Int
)

data class LayoutNode(
    val node: TreemapNode,
    val rect: Rect,
    val children: List<LayoutNode>
)

class TreemapHierarchyBuilder(private val data: TreeVisualData) {

    // Genera el nodo raiz virtual agrupando todos los subarboles superiores
    fun build(): TreemapNode {
        val (childrenMap, childIndices) = buildRelationships()
        val rootIndices = (0 until data.count).filter { it !in childIndices }
        val topNodes = rootIndices.map { buildNode(it, childrenMap) }

        return TreemapNode(
            index = -1,
            id = -1,
            colorValue = 0f,
            children = topNodes,
            weight = topNodes.sumOf { it.weight }
        )
    }

    private fun buildRelationships(): Pair<Map<Int, List<Int>>, Set<Int>> {
        val childrenMap = mutableMapOf<Int, MutableList<Int>>()
        val childIndices = mutableSetOf<Int>()

        for (i in 0 until data.l.size step 2) {
            val parentIdx = data.l[i]
            val childIdx = data.l.getOrNull(i + 1) ?: continue
            childrenMap.getOrPut(parentIdx) { mutableListOf() }.add(childIdx)
            childIndices.add(childIdx)
        }
        return childrenMap to childIndices
    }

    private fun buildNode(idx: Int, childrenMap: Map<Int, List<Int>>): TreemapNode {
        val childNodes = (childrenMap[idx] ?: emptyList()).map { buildNode(it, childrenMap) }
        val weight = if (childNodes.isEmpty()) 1 else childNodes.sumOf { it.weight }

        return TreemapNode(
            index = idx,
            id = data.ids.getOrElse(idx) { -1 },
            colorValue = data.c.getOrElse(idx) { 0.5f },
            children = childNodes,
            weight = weight
        )
    }
}

object TreemapLayoutEngine {

    // Divide recursivamente el area normalizada proporcionalmente al peso de cada subarbol
    fun computeLayout(node: TreemapNode, area: Rect): LayoutNode {
        if (node.children.isEmpty()) return LayoutNode(node, area, emptyList())

        val totalWeight = node.children.sumOf { it.weight }.toFloat().coerceAtLeast(1f)
        val horizontalSplit = area.width > area.height
        val childLayouts = mutableListOf<LayoutNode>()
        var cursor = 0f

        for (child in node.children) {
            val fraction = child.weight / totalWeight
            val childRect = createChildRect(area, cursor, fraction, horizontalSplit)
            cursor += if (horizontalSplit) childRect.width else childRect.height
            childLayouts.add(computeLayout(child, childRect))
        }
        return LayoutNode(node, area, childLayouts)
    }

    private fun createChildRect(area: Rect, offset: Float, fraction: Float, horizontal: Boolean): Rect {
        return if (horizontal) {
            val width = area.width * fraction
            Rect(area.left + offset, area.top, area.left + offset + width, area.bottom)
        } else {
            val height = area.height * fraction
            Rect(area.left, area.top + offset, area.right, area.top + offset + height)
        }
    }

    fun findClicked(layout: LayoutNode, tapOffset: Offset, canvasWidth: Float, canvasHeight: Float): LayoutNode? {
        val screenRect = Rect(
            left = layout.rect.left * canvasWidth,
            top = layout.rect.top * canvasHeight,
            right = layout.rect.right * canvasWidth,
            bottom = layout.rect.bottom * canvasHeight
        )
        if (!screenRect.contains(tapOffset)) return null

        for (child in layout.children) {
            val hit = findClicked(child, tapOffset, canvasWidth, canvasHeight)
            if (hit != null) return hit
        }
        return layout
    }
}
