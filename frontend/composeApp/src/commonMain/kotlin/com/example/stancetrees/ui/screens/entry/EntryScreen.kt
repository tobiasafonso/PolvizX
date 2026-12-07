package com.example.stancetrees.ui.screens.entry

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.stancetrees.data.model.TreeReference
import com.example.stancetrees.data.repository.TreeRepository
import com.example.stancetrees.data.repository.TweetOEmbedService
import com.example.stancetrees.domain.tree.TimelineEvaluator
import com.example.stancetrees.domain.tree.TreeGraphAnalyzer
import com.example.stancetrees.shared.TreeVisualData
import com.example.stancetrees.state.EntryScreenController
import com.example.stancetrees.state.EntryScreenState
import com.example.stancetrees.state.ViewTransformController
import com.example.stancetrees.ui.components.NodeDetailsSheetContent
import com.example.stancetrees.ui.components.NodeItemsDialog
import com.example.stancetrees.ui.theme.AppColors
import com.example.stancetrees.ui.theme.CustomIcon
import com.example.stancetrees.ui.theme.IconType
import kotlinx.coroutines.delay

//------------------------------------------------------------------#
//                          EntryScreen                             #
//----Responsabilidad:----------------------------------------------#
//    - Orquestar el visor interactivo principal del arbol de       #
//      posturas conectando el grafo 2D, paneles HUD y dialogos     #
//------------------------------------------------------------------#

private const val TREE_ANIM_DURATION_MS = 3000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(
    tree: TreeReference,
    repository: TreeRepository,
    oEmbedService: TweetOEmbedService,
    data: TreeVisualData,
    onBack: () -> Unit,
    onNavigateToNodeView: (Int) -> Unit,
    initialZoomNodeId: Int
) {
    val squashedData = remember(data) { TreeGraphAnalyzer.squashVertically(data) }
    val nodeDepths = remember(squashedData) { TreeGraphAnalyzer.computeNormalizedDepths(squashedData) }
    val parentIndices = remember(squashedData) { TreeGraphAnalyzer.buildParentIndices(squashedData) }
    val idToIndex = remember(squashedData) { TreeGraphAnalyzer.buildIdToIndexMap(squashedData) }
    val birthProgress = remember(squashedData) { TimelineEvaluator.computeBirthProgress(squashedData) }

    val state = remember { EntryScreenState() }
    val scope = rememberCoroutineScope()
    val controller = remember(repository, tree) {
        EntryScreenController(state, repository, tree, scope)
    }
    val treeAnimProgress = remember { Animatable(0f) }

    LaunchedEffect(squashedData) {
        if (squashedData.timelineLabels.isNotEmpty()) {
            state.dateFilterStartIdx = 0
            state.dateFilterEndIdx = squashedData.timelineLabels.size - 1
            state.timelineProgress = 0f
        }
        controller.loadTopBranches(squashedData, idToIndex)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(AppColors.CanvasBackground)) {
        val density = LocalDensity.current
        val screenWidthPx = with(density) { maxWidth.toPx() }
        val screenHeightPx = with(density) { maxHeight.toPx() }
        val viewController = remember(squashedData, screenWidthPx, screenHeightPx) {
            ViewTransformController(state, squashedData, idToIndex, screenWidthPx, screenHeightPx)
        }

        LaunchedEffect(squashedData, initialZoomNodeId) {
            if (initialZoomNodeId != -1) {
                viewController.zoomToNode(initialZoomNodeId)
                state.isInitialized = true
            } else if (!state.isInitialized) {
                viewController.applyInitialTransform()
            }
            treeAnimProgress.snapTo(0f)
            treeAnimProgress.animateTo(1f, tween(TREE_ANIM_DURATION_MS, easing = FastOutSlowInEasing))
        }

        val isTimeline = state.isTimelineActive &&
            squashedData.timelineLabels.isNotEmpty() &&
            squashedData.sizesOverTime.isNotEmpty()
        val evaluator = remember(squashedData, isTimeline, state.timelineProgress) {
            TimelineEvaluator(squashedData, isTimeline, state.timelineProgress, parentIndices, birthProgress)
        }
        val totalActiveNodes = remember(evaluator) { evaluator.countActiveNodes() }
        val dynamicBranchStats = remember(state.branchSubtrees, evaluator, totalActiveNodes) {
            evaluator.computeDynamicBranchStats(state.branchSubtrees, idToIndex, totalActiveNodes)
        }

        TreeGraphViewport(
            state = state,
            data = squashedData,
            nodeDepths = nodeDepths,
            idToIndex = idToIndex,
            evaluator = evaluator,
            animProgress = treeAnimProgress.value,
            viewController = viewController,
            onNavigateToNodeView = onNavigateToNodeView
        ) {
            LeftControlsPanel(state, squashedData, viewController, dynamicBranchStats, onBack)
            MarginBranchAnnotations(state, viewController, controller, dynamicBranchStats, screenWidthPx)
            TweetSearchBar(state, squashedData, controller)
            SelectedNodeCard(state.selectedNodeId, onNavigateToNodeView)
            ZoomControlsColumn(
                isInitialized = state.isInitialized,
                onZoomIn = { viewController.zoomIn() },
                onReset = { viewController.resetView() },
                onZoomOut = { viewController.zoomOut() },
                onOpenGlobe = { controller.openGlobe() }
            )
            NodeInfoFloatingButton(visible = state.selectedNodeId != null) {
                state.selectedNodeId?.let { controller.inspectNode(it) }
            }
            TimelinePlayerBar(state, squashedData)

            if (!state.showNodeInfoSheet && !state.showBranchDetailsDialog && state.selectedBranchId == null) {
                GlobalStanceCard(
                    data = squashedData,
                    evaluator = evaluator,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp)
                )
            }
            val legendBottom = if (state.selectedNodeId != null) 96.dp else 24.dp
            ColorScaleLegend(
                isHeatmapActive = state.isTreeHeatmapActive,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = legendBottom)
            )
        }

        GlobeWebViewModal(state.showGlobeWebView, state.currentGlobeUrl) { state.showGlobeWebView = false }
        EntryErrorSnackbar(state)
    }

    EntryModalOverlays(state = state, controller = controller, oEmbedService = oEmbedService)
}

@Composable
private fun BoxScope.NodeInfoFloatingButton(visible: Boolean, onClick: () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.BottomStart),
        enter = fadeIn() + slideInVertically(),
        exit = fadeOut() + slideOutVertically()
    ) {
        Row(modifier = Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            IconButton(
                onClick = onClick,
                modifier = Modifier.background(AppColors.AccentPurple, CircleShape).size(48.dp)
            ) {
                CustomIcon(IconType.Info, color = Color.Black)
            }
        }
    }
}

@Composable
private fun BoxScope.EntryErrorSnackbar(state: EntryScreenState) {
    state.errorBannerMessage?.let { msg ->
        Snackbar(
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            containerColor = AppColors.CardSurface,
            contentColor = AppColors.ErrorRed
        ) { Text(msg) }
        LaunchedEffect(msg) {
            delay(3000)
            state.errorBannerMessage = null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryModalOverlays(
    state: EntryScreenState,
    controller: EntryScreenController,
    oEmbedService: TweetOEmbedService
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    if (state.showNodeInfoSheet && state.inspectedNode != null) {
        ModalBottomSheet(
            onDismissRequest = { state.showNodeInfoSheet = false },
            sheetState = sheetState,
            containerColor = AppColors.SurfaceDark,
            contentColor = AppColors.TextPrimary
        ) {
            NodeDetailsSheetContent(
                node = state.inspectedNode!!,
                onDismiss = { state.showNodeInfoSheet = false },
                onTopicClick = { topicId -> controller.inspectNode(topicId) },
                onViewItemsClick = { nodeId ->
                    state.showNodeInfoSheet = false
                    controller.fetchNodeItems(nodeId)
                }
            )
        }
    }

    if (state.showNodeItemsDialog && state.selectedNodeId != null) {
        NodeItemsDialog(
            nodeId = state.selectedNodeId!!,
            isLoading = state.itemsLoading,
            response = state.nodeItems,
            error = state.itemsError,
            oEmbedCache = state.oEmbedCache,
            oEmbedService = oEmbedService,
            onDismiss = { state.showNodeItemsDialog = false }
        )
    }

    if (state.showBranchDetailsDialog && state.selectedBranchId != null) {
        BranchDetailsDialog(
            branchId = state.selectedBranchId!!,
            isLoading = state.branchDetailsLoading,
            response = state.branchDetailsResponse,
            error = state.branchDetailsError,
            onDismiss = {
                state.showBranchDetailsDialog = false
                state.selectedBranchId = null
                state.highlightedNodeIds = emptySet()
            }
        )
    }

    if (state.showHelpDialog) {
        HelpVisualGuideDialog(onDismiss = { state.showHelpDialog = false })
    }
}
