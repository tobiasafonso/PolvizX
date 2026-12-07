package com.example.stancetrees.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.example.stancetrees.data.model.NodeDetailsResponse
import com.example.stancetrees.data.model.NodeItemsResponse
import com.example.stancetrees.data.model.OEmbedResult
import com.example.stancetrees.data.model.TreeReference
import com.example.stancetrees.data.repository.TreeRepository
import com.example.stancetrees.domain.tree.TreeGraphAnalyzer
import com.example.stancetrees.shared.BranchSummary
import com.example.stancetrees.shared.Node
import com.example.stancetrees.shared.TreeVisualData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

//------------------------------------------------------------------#
//                     EntryScreenController                        #
//----Responsabilidad:----------------------------------------------#
//    - Mantener el estado interactivo del grafo 2D (zoom, paneo,   #
//      busqueda ES, ramas principales, inspeccion y timeline)      #
//------------------------------------------------------------------#

private const val MIN_VIEW_SCALE = 0.001f

class EntryScreenState {
    var offset by mutableStateOf(Offset.Zero)
    var scale by mutableStateOf(1f)
    var isInitialized by mutableStateOf(false)
    var showGlobeWebView by mutableStateOf(false)
    var currentGlobeUrl by mutableStateOf("")
    var selectedNodeId by mutableStateOf<Int?>(null)
    var inspectedNode by mutableStateOf<Node?>(null)
    var colorRange by mutableStateOf(0f..1f)
    var showFilterMenu by mutableStateOf(false)
    var showNodeInfoSheet by mutableStateOf(false)
    var showHelpDialog by mutableStateOf(false)
    var errorBannerMessage by mutableStateOf<String?>(null)

    // Busqueda en Elasticsearch
    var searchQuery by mutableStateOf("")
    var highlightedNodeIds by mutableStateOf<Set<Int>>(emptySet())
    var isSearching by mutableStateOf(false)
    var showAncestors by mutableStateOf(true)

    // Elementos de nodo y cache oEmbed
    var showNodeItemsDialog by mutableStateOf(false)
    var itemsLoading by mutableStateOf(false)
    var nodeItems by mutableStateOf<NodeItemsResponse?>(null)
    var itemsError by mutableStateOf<String?>(null)
    val oEmbedCache = mutableStateMapOf<String, OEmbedResult>()

    // Panel de ramas principales
    var showBranchPanel by mutableStateOf(false)
    var branchSummaries by mutableStateOf<List<BranchSummary>>(emptyList())
    var branchSubtrees by mutableStateOf<Map<Int, Set<Int>>>(emptyMap())
    var selectedBranchId by mutableStateOf<Int?>(null)
    var showMarginAnnotations by mutableStateOf(true)
    var branchesLoading by mutableStateOf(false)

    // Dialogo de detalle de rama
    var showBranchDetailsDialog by mutableStateOf(false)
    var branchDetailsLoading by mutableStateOf(false)
    var branchDetailsResponse by mutableStateOf<NodeDetailsResponse?>(null)
    var branchDetailsError by mutableStateOf<String?>(null)

    // Evolucion temporal
    var isTimelineActive by mutableStateOf(false)
    var isPlaying by mutableStateOf(false)
    var timelineProgress by mutableStateOf(0f)
    var isTreeHeatmapActive by mutableStateOf(false)
    var dateFilterStartIdx by mutableStateOf(0)
    var dateFilterEndIdx by mutableStateOf(0)
}

class ViewTransformController(
    private val state: EntryScreenState,
    private val data: TreeVisualData,
    private val idToIndex: Map<Int, Int>,
    private val screenWidthPx: Float,
    private val screenHeightPx: Float
) {
    fun calculateInitialTransform(): Pair<Float, Offset> {
        if (data.count == 0) return 1f to Offset.Zero
        val minX = data.x.minOrNull() ?: 0f
        val maxX = data.x.maxOrNull() ?: 0f
        val minY = data.y.minOrNull() ?: 0f
        val maxY = data.y.maxOrNull() ?: 0f

        val dataWidth = maxX - minX
        val dataHeight = maxY - minY
        val scaleX = if (dataWidth > 0) screenWidthPx / dataWidth else 1f
        val scaleY = if (dataHeight > 0) screenHeightPx / dataHeight else 1f
        val newScale = (minOf(scaleX, scaleY) * 0.9f).coerceAtLeast(MIN_VIEW_SCALE)

        val centerX = minX + dataWidth / 2f
        val centerY = minY + dataHeight / 2f
        val offsetX = (screenWidthPx / 2f) - (centerX * newScale)
        val offsetY = (screenHeightPx / 2f) - (centerY * newScale)
        return newScale to Offset(offsetX, offsetY)
    }

    fun zoomToNode(nodeId: Int, targetScale: Float = 1.5f) {
        val idx = idToIndex[nodeId] ?: return
        val clampedScale = targetScale.coerceAtLeast(MIN_VIEW_SCALE)
        state.scale = clampedScale
        state.offset = Offset(
            (screenWidthPx / 2f) - (data.x[idx] * clampedScale),
            (screenHeightPx / 2f) - (data.y[idx] * clampedScale)
        )
        state.selectedNodeId = nodeId
    }

    fun applyInitialTransform() {
        val (newScale, newOffset) = calculateInitialTransform()
        state.scale = newScale
        state.offset = newOffset
        state.isInitialized = true
    }

    fun zoomIn() = zoomCenteredBy(1.5f)
    fun zoomOut() = zoomCenteredBy(1f / 1.5f)
    fun resetView() = applyInitialTransform()

    fun applyTransformGesture(centroid: Offset, pan: Offset, zoom: Float) {
        val oldScale = state.scale
        val newScale = (state.scale * zoom).coerceAtLeast(MIN_VIEW_SCALE)
        state.offset = (state.offset + pan - centroid) * (newScale / oldScale) + centroid
        state.scale = newScale
    }

    private fun zoomCenteredBy(factor: Float) {
        val center = Offset(screenWidthPx / 2f, screenHeightPx / 2f)
        val newScale = (state.scale * factor).coerceAtLeast(MIN_VIEW_SCALE)
        state.offset = (state.offset - center) * (newScale / state.scale) + center
        state.scale = newScale
    }
}

class EntryScreenController(
    private val state: EntryScreenState,
    private val repository: TreeRepository,
    private val tree: TreeReference,
    private val scope: CoroutineScope
) {
    fun inspectNode(nodeId: Int) {
        scope.launch {
            try {
                val response = repository.getNodeHierarchy(tree, nodeId)
                state.inspectedNode = response.root
                state.showNodeInfoSheet = true
            } catch (e: Exception) {
                state.errorBannerMessage = "Failed to inspect node #$nodeId: ${e.message}"
            }
        }
    }

    fun fetchNodeItems(nodeId: Int) {
        scope.launch {
            state.selectedNodeId = nodeId
            state.itemsLoading = true
            state.itemsError = null
            state.nodeItems = null
            state.showNodeItemsDialog = true
            try {
                state.nodeItems = repository.getNodeItems(tree, nodeId)
            } catch (e: Exception) {
                state.itemsError = "Failed to load elements: ${e.message}"
            } finally {
                state.itemsLoading = false
            }
        }
    }

    fun openBranchDetails(branchId: Int, viewController: ViewTransformController) {
        viewController.zoomToNode(branchId)
        val togglingOff = state.selectedBranchId == branchId
        state.selectedBranchId = if (togglingOff) null else branchId
        state.highlightedNodeIds = if (togglingOff) {
            emptySet()
        } else {
            state.branchSubtrees[branchId].orEmpty()
        }
        if (togglingOff) return

        state.showBranchDetailsDialog = true
        state.branchDetailsLoading = true
        state.branchDetailsError = null
        state.branchDetailsResponse = null
        scope.launch {
            try {
                state.branchDetailsResponse = repository.getNodeDetails(tree, branchId)
            } catch (e: Exception) {
                state.branchDetailsError = e.message ?: "Failed to load details"
            } finally {
                state.branchDetailsLoading = false
            }
        }
    }

    // Carga las ramas principales y obtiene su nombre limpio desde el servidor
    suspend fun loadTopBranches(data: TreeVisualData, idToIndex: Map<Int, Int>) {
        if (data.count == 0) {
            state.branchSummaries = emptyList()
            state.branchSubtrees = emptyMap()
            return
        }
        state.branchesLoading = true
        try {
            val topBranches = TreeGraphAnalyzer.computeTopBranches(data)
            val summaries = mutableListOf<BranchSummary>()
            val subtrees = mutableMapOf<Int, Set<Int>>()

            for ((nodeId, descendants) in topBranches) {
                subtrees[nodeId] = descendants
                summaries.add(buildBranchSummary(nodeId, descendants, data, idToIndex))
            }
            state.branchSummaries = summaries
            state.branchSubtrees = subtrees
        } finally {
            state.branchesLoading = false
        }
    }

    private suspend fun buildBranchSummary(
        nodeId: Int,
        descendants: Set<Int>,
        data: TreeVisualData,
        idToIndex: Map<Int, Int>
    ): BranchSummary {
        val avgColor = descendants.mapNotNull { idToIndex[it]?.let { idx -> data.c[idx] } }
            .average()
            .let { if (it.isNaN()) 0.5f else it.toFloat() }
        val pct = descendants.size.toFloat() / data.count * 100f
        val label = try {
            val details = repository.getNodeDetails(tree, nodeId)
            TreeGraphAnalyzer.cleanNodeName(details.name)
        } catch (e: Exception) {
            state.errorBannerMessage = "Branch #$nodeId label fallback: ${e.message}"
            "Branch $nodeId"
        }
        return BranchSummary(nodeId, label, descendants.size, pct, avgColor)
    }

    suspend fun searchTweets(query: String, data: TreeVisualData) {
        if (query.isBlank()) {
            state.highlightedNodeIds = emptySet()
            return
        }
        state.isSearching = true
        try {
            val result = repository.searchTweets(tree, query)
            val matchingTopics = result.matching_topic_ids.toSet()
            state.highlightedNodeIds = if (state.showAncestors) {
                TreeGraphAnalyzer.computeAncestors(matchingTopics, data)
            } else {
                matchingTopics
            }
        } catch (e: Exception) {
            state.highlightedNodeIds = emptySet()
            state.errorBannerMessage = "Search error: ${e.message}"
        } finally {
            state.isSearching = false
        }
    }

    fun openGlobe() {
        state.currentGlobeUrl = repository.getGlobeUrl(tree)
        state.showGlobeWebView = true
    }
}
