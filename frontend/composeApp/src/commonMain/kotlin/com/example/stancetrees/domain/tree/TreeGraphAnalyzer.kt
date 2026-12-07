package com.example.stancetrees.domain.tree

import com.example.stancetrees.shared.Node
import com.example.stancetrees.shared.TreeVisualData
import kotlin.math.sqrt

//------------------------------------------------------------------#
//                        TreeGraphAnalyzer                         #
//----Responsabilidad:----------------------------------------------#
//    - Concentrar los algoritmos puros de grafo sobre el arbol de  #
//      posturas (ramas, ancestros, profundidades y distribucion)   #
//------------------------------------------------------------------#

data class GlobalStanceDistribution(
    val proPct: Int,
    val neuPct: Int,
    val antiPct: Int,
    val totalNodes: Int
)

data class StanceBreakdown(
    val proPct: Int,
    val antiPct: Int,
    val neuPct: Int
) {
    val hasValues: Boolean get() = proPct > 0 || antiPct > 0 || neuPct > 0
}

object TreeGraphAnalyzer {

    private const val DEFAULT_MAX_TAP_DISTANCE = 20f

    // Ajusta el alto del layout visual manteniendo una relacion de aspecto comoda
    fun squashVertically(data: TreeVisualData): TreeVisualData {
        val minY = data.y.minOrNull() ?: 0f
        val maxY = data.y.maxOrNull() ?: 0f
        val dataHeight = maxY - minY
        if (dataHeight <= 0f) return data

        val minX = data.x.minOrNull() ?: 0f
        val maxX = data.x.maxOrNull() ?: 0f
        val targetHeight = (maxX - minX) * 0.6f
        if (targetHeight <= 0f) return data

        val squashedY = data.y.map { y -> minY + ((y - minY) / dataHeight) * targetHeight }
        return data.copy(y = squashedY)
    }

    // Normaliza la profundidad vertical de cada nodo entre 0 (raiz) y 1 (hoja mas profunda)
    fun computeNormalizedDepths(data: TreeVisualData): FloatArray {
        if (data.count == 0) return floatArrayOf()
        val minY = data.y.minOrNull() ?: 0f
        val maxY = data.y.maxOrNull() ?: 0f
        val range = maxY - minY
        if (range <= 0f) return FloatArray(data.count) { 0f }
        return FloatArray(data.count) { i -> (data.y[i] - minY) / range }
    }

    // Construye un arreglo donde cada posicion guarda el indice del nodo padre (o -1 para raiz)
    fun buildParentIndices(data: TreeVisualData): IntArray {
        return IntArray(data.count) { -1 }.apply {
            for (i in 0 until data.l.size step 2) {
                val parentIdx = data.l[i]
                val childIdx = data.l.getOrNull(i + 1) ?: continue
                if (childIdx in indices) {
                    this[childIdx] = parentIdx
                }
            }
        }
    }

    // Construye un diccionario de lookup O(1) entre ID del nodo y su indice en los arrays paralelos
    fun buildIdToIndexMap(data: TreeVisualData): Map<Int, Int> {
        val map = HashMap<Int, Int>(data.ids.size)
        data.ids.forEachIndexed { idx, id -> map[id] = idx }
        return map
    }

    // Retorna el ID del nodo mas cercano al toque dentro del radio tolerado segun zoom
    fun findClosestNode(clickX: Float, clickY: Float, data: TreeVisualData, scale: Float): Int? {
        var minDist = Float.MAX_VALUE
        var closestIdx = -1
        val threshold = DEFAULT_MAX_TAP_DISTANCE / scale

        for (i in 0 until data.count) {
            val dx = clickX - data.x[i]
            val dy = clickY - data.y[i]
            val dist = sqrt(dx * dx + dy * dy)
            if (dist < threshold && dist < minDist) {
                minDist = dist
                closestIdx = i
            }
        }
        return if (closestIdx != -1) data.ids[closestIdx] else null
    }

    // Traza hacia arriba desde cada topico encontrado hasta la raiz para resaltar caminos completos
    fun computeAncestors(matchingTopicIds: Set<Int>, data: TreeVisualData): Set<Int> {
        val childToParent = buildChildToParentIdMap(data)
        val allHighlighted = mutableSetOf<Int>()
        for (topicId in matchingTopicIds) {
            var current: Int? = topicId
            while (current != null && current !in allHighlighted) {
                allHighlighted.add(current)
                current = childToParent[current]
            }
        }
        return allHighlighted
    }

    private fun buildChildToParentIdMap(data: TreeVisualData): Map<Int, Int> {
        val map = mutableMapOf<Int, Int>()
        for (i in 0 until data.l.size step 2) {
            val parentIdx = data.l[i]
            val childIdx = data.l.getOrNull(i + 1) ?: continue
            if (parentIdx < data.ids.size && childIdx < data.ids.size) {
                map[data.ids[childIdx]] = data.ids[parentIdx]
            }
        }
        return map
    }

    // Extrae las ramas mas representativas dividiendo troncos que superen el umbral
    fun computeTopBranches(
        data: TreeVisualData,
        splitThreshold: Float = 0.20f,
        maxSplits: Int = 100,
        limit: Int = 6
    ): List<Pair<Int, Set<Int>>> {
        if (data.ids.isEmpty()) return emptyList()
        val (parentToChildren, hasParent) = buildAdjacencyById(data)
        val rootId = data.ids.firstOrNull { it !in hasParent } ?: return emptyList()
        val rootChildren = parentToChildren[rootId] ?: return emptyList()

        val branches = rootChildren
            .map { childId -> childId to collectDescendants(childId, parentToChildren) }
            .toMutableList()

        splitOversizedBranches(branches, parentToChildren, data.count, splitThreshold, maxSplits)
        return branches.sortedByDescending { it.second.size }.take(limit)
    }

    private fun buildAdjacencyById(data: TreeVisualData): Pair<Map<Int, List<Int>>, Set<Int>> {
        val parentToChildren = mutableMapOf<Int, MutableList<Int>>()
        val hasParent = mutableSetOf<Int>()
        for (i in 0 until data.l.size step 2) {
            val parentIdx = data.l[i]
            val childIdx = data.l.getOrNull(i + 1) ?: continue
            if (parentIdx < data.ids.size && childIdx < data.ids.size) {
                val parentId = data.ids[parentIdx]
                val childId = data.ids[childIdx]
                parentToChildren.getOrPut(parentId) { mutableListOf() }.add(childId)
                hasParent.add(childId)
            }
        }
        return parentToChildren to hasParent
    }

    private fun collectDescendants(nodeId: Int, adjacency: Map<Int, List<Int>>): Set<Int> {
        val result = mutableSetOf(nodeId)
        val queue = ArrayDeque<Int>().apply { add(nodeId) }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            adjacency[current]?.forEach { child ->
                if (result.add(child)) queue.add(child)
            }
        }
        return result
    }

    private fun splitOversizedBranches(
        branches: MutableList<Pair<Int, Set<Int>>>,
        adjacency: Map<Int, List<Int>>,
        totalNodes: Int,
        threshold: Float,
        maxSplits: Int
    ) {
        var splits = 0
        while (splits < maxSplits) {
            val largestIdx = branches.indices.maxByOrNull { branches[it].second.size } ?: break
            val (nodeId, descendants) = branches[largestIdx]
            val pct = descendants.size.toFloat() / totalNodes
            val children = adjacency[nodeId]
            if (pct <= threshold || children.isNullOrEmpty()) break

            branches.removeAt(largestIdx)
            children.forEach { childId -> branches.add(childId to collectDescendants(childId, adjacency)) }
            splits++
        }
    }

    // Limpia nombres crudos de topicos removiendo menciones, numeros y particulas cortas
    fun cleanNodeName(rawName: String): String {
        val cleaned = rawName
            .split("_")
            .filter { it.length > 2 }
            .filter { !it.contains("@") }
            .filter { word -> word.none { it.isDigit() } }
            .take(3)
            .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

        return cleaned.ifBlank {
            rawName.split("_").joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
        }
    }

    // Calcula porcentajes Pro/Neutral/Anti sobre las hojas activas (corrigiendo comparacion por indice)
    fun calculateGlobalStance(data: TreeVisualData, evaluator: TimelineEvaluator): GlobalStanceDistribution {
        if (data.count == 0) return GlobalStanceDistribution(0, 0, 0, 0)

        val parentIndices = HashSet<Int>()
        for (i in 0 until data.l.size step 2) {
            parentIndices.add(data.l[i])
        }

        val leafIndices = (0 until data.count).filter { it !in parentIndices && evaluator.isNodeActive(it) }
        val targetIndices = leafIndices.ifEmpty {
            (0 until data.count).filter { evaluator.isNodeActive(it) }
        }
        if (targetIndices.isEmpty()) return GlobalStanceDistribution(0, 0, 0, 0)

        return summarizeStances(targetIndices, evaluator)
    }

    private fun summarizeStances(indices: List<Int>, evaluator: TimelineEvaluator): GlobalStanceDistribution {
        var pro = 0
        var anti = 0
        for (idx in indices) {
            val stance = evaluator.stanceValue(idx)
            when {
                stance > 0.6f -> pro++
                stance < 0.4f -> anti++
            }
        }
        val total = indices.size
        val proPct = (pro.toFloat() / total * 100).toInt()
        val antiPct = (anti.toFloat() / total * 100).toInt()
        val neuPct = (100 - proPct - antiPct).coerceAtLeast(0)
        return GlobalStanceDistribution(proPct, neuPct, antiPct, total)
    }

    // Parsea cadenas textuales de postura de rama ("62% Pro, 32% Anti, 6% Neutral" o unanimidades)
    fun parseStanceBreakdown(stanceText: String): StanceBreakdown {
        if (stanceText.contains("Unanimous Pro")) return StanceBreakdown(100, 0, 0)
        if (stanceText.contains("Unanimous Anti")) return StanceBreakdown(0, 100, 0)
        if (!stanceText.contains("%")) return StanceBreakdown(0, 0, 0)

        var pro = 0
        var anti = 0
        var neu = 0
        stanceText.split(",").forEach { part ->
            val trimmed = part.trim()
            val value = trimmed.substringBefore("%").trim().toIntOrNull() ?: 0
            when {
                trimmed.contains("Pro") -> pro = value
                trimmed.contains("Anti") -> anti = value
                trimmed.contains("Neutral") -> neu = value
            }
        }
        return StanceBreakdown(pro, anti, neu)
    }

    // Calcula la profundidad BFS de cada nodo para el layout del subarbol en NodeView
    fun calculateHierarchyLevels(rootId: Int, nodeMap: Map<Int, Node>): Map<Int, Int> {
        val levels = mutableMapOf<Int, Int>()
        val queue = ArrayDeque<Pair<Int, Int>>()
        val visited = mutableSetOf<Int>()

        if (rootId in nodeMap) {
            queue.add(rootId to 0)
            visited.add(rootId)
        }
        while (queue.isNotEmpty()) {
            val (nodeId, level) = queue.removeFirst()
            levels[nodeId] = level
            enqueueChild(nodeMap[nodeId]?.child_left, level + 1, visited, queue)
            enqueueChild(nodeMap[nodeId]?.child_right, level + 1, visited, queue)
        }
        return levels
    }

    private fun enqueueChild(
        childId: Int?,
        nextLevel: Int,
        visited: MutableSet<Int>,
        queue: ArrayDeque<Pair<Int, Int>>
    ) {
        if (childId != null && visited.add(childId)) {
            queue.add(childId to nextLevel)
        }
    }

    // Obtiene el recorrido in-order horizontal para ubicar nodos sin superposiciones
    fun collectInOrder(nodeId: Int?, nodeMap: Map<Int, Node>, order: MutableList<Int>) {
        val node = nodeId?.let { nodeMap[it] } ?: return
        collectInOrder(node.child_left, nodeMap, order)
        order.add(node.id)
        collectInOrder(node.child_right, nodeMap, order)
    }
}
