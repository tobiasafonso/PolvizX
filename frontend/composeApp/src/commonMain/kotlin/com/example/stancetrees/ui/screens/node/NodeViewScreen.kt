package com.example.stancetrees.ui.screens.node

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.stancetrees.data.model.TreeReference
import com.example.stancetrees.data.repository.TreeRepository
import com.example.stancetrees.data.repository.TweetOEmbedService
import com.example.stancetrees.shared.TreeVisualData
import com.example.stancetrees.state.NodeViewController
import com.example.stancetrees.state.NodeViewState
import com.example.stancetrees.state.NodeViewUiState
import com.example.stancetrees.ui.components.NodeDetailsSheetContent
import com.example.stancetrees.ui.components.NodeItemsDialog
import com.example.stancetrees.ui.theme.AppColors
import com.example.stancetrees.ui.theme.CustomIcon
import com.example.stancetrees.ui.theme.IconType
import kotlinx.coroutines.delay

//------------------------------------------------------------------#
//                         NodeViewScreen                           #
//----Responsabilidad:----------------------------------------------#
//    - Coordinar la exploracion paso a paso de un subarbol         #
//      jerarquico con minimapa, hoja de detalles y opiniones       #
//------------------------------------------------------------------#

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeViewScreen(
    tree: TreeReference,
    repository: TreeRepository,
    oEmbedService: TweetOEmbedService,
    initialRootId: Int,
    onBack: () -> Unit,
    treeVisualData: TreeVisualData,
    onNavigateToEntry: (Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    val state = remember { NodeViewState(initialRootId) }
    val controller = remember(repository, tree) {
        NodeViewController(state, repository, tree, scope)
    }
    val infoSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val configSheetState = rememberModalBottomSheetState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(AppColors.BackgroundStart)) {
        val verticalSpacing = 180f * state.nodeSizeFactor

        LaunchedEffect(state.currentRootId, state.levels) {
            if (state.levels.isNotBlank()) controller.fetchTreeData(state.currentRootId, state.levels)
        }
        LaunchedEffect(maxHeight, verticalSpacing) {
            val newLevels = (maxHeight.value / verticalSpacing).toInt().coerceIn(2, 8).toString()
            if (state.levels != newLevels) state.levels = newLevels
        }

        AnimatedContent(targetState = state.uiState, label = "NodeViewState") { uiState ->
            when (uiState) {
                is NodeViewUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AppColors.AccentPurple)
                }
                is NodeViewUiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(uiState.message, color = AppColors.ErrorRed)
                }
                is NodeViewUiState.Success -> NodeHierarchyCanvas(
                    response = uiState.response,
                    selectedNodeId = state.selectedNodeId,
                    verticalSpacing = verticalSpacing,
                    nodeSizeFactor = state.nodeSizeFactor,
                    maxWidth = this@BoxWithConstraints.maxWidth,
                    onNodeClick = { controller.handleNodeClick(it) }
                )
            }
        }

        NodeViewTopBar(
            currentRootId = state.currentRootId,
            onBack = { controller.navigateBackHistory(onBack) }
        )

        Row(
            modifier = Modifier.align(Alignment.BottomStart).padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            IconButton(
                onClick = { state.showConfigSheet = true },
                modifier = Modifier.background(AppColors.CardSurface, CircleShape).size(48.dp)
            ) { CustomIcon(IconType.Settings, color = AppColors.TextPrimary) }
            IconButton(
                onClick = { controller.inspectNode(state.selectedNodeId) },
                modifier = Modifier.background(AppColors.AccentPurple, CircleShape).size(48.dp)
            ) { CustomIcon(IconType.Info, color = Color.Black) }
        }

        CollapsibleMinimap(
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 48.dp, end = 16.dp),
            allNodesData = treeVisualData,
            focusedNodeId = state.selectedNodeId,
            onNodeClick = { onNavigateToEntry(state.selectedNodeId) }
        )

        state.actionError?.let { errorMsg ->
            Snackbar(
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                containerColor = AppColors.CardSurface,
                contentColor = AppColors.ErrorRed
            ) { Text(errorMsg) }
            LaunchedEffect(errorMsg) {
                delay(3000)
                state.actionError = null
            }
        }
    }

    NodeViewOverlays(state, controller, oEmbedService, infoSheetState, configSheetState)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NodeViewOverlays(
    state: NodeViewState,
    controller: NodeViewController,
    oEmbedService: TweetOEmbedService,
    infoSheetState: SheetState,
    configSheetState: SheetState
) {
    if (state.showNodeInfoSheet && state.inspectedNode != null) {
        ModalBottomSheet(
            onDismissRequest = { state.showNodeInfoSheet = false },
            sheetState = infoSheetState,
            containerColor = AppColors.CardSurface.copy(alpha = 0.85f),
            contentColor = AppColors.TextPrimary,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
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

    if (state.showNodeItemsDialog) {
        NodeItemsDialog(
            nodeId = state.selectedNodeId,
            isLoading = state.itemsLoading,
            response = state.nodeItems,
            error = state.itemsError,
            oEmbedCache = state.oEmbedCache,
            oEmbedService = oEmbedService,
            onDismiss = { state.showNodeItemsDialog = false }
        )
    }

    if (state.showConfigSheet) {
        ModalBottomSheet(
            onDismissRequest = { state.showConfigSheet = false },
            sheetState = configSheetState,
            containerColor = AppColors.CardSurface.copy(alpha = 0.85f),
            contentColor = AppColors.TextPrimary,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            NodeSizeConfigSheet(
                nodeSizeFactor = state.nodeSizeFactor,
                onNodeSizeChange = { state.nodeSizeFactor = it },
                onDismiss = { state.showConfigSheet = false }
            )
        }
    }
}

@Composable
private fun NodeViewTopBar(currentRootId: Int, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(start = 16.dp, top = 48.dp)) {
            Surface(
                onClick = onBack,
                shape = RoundedCornerShape(12.dp),
                color = AppColors.CardSurface.copy(alpha = 0.8f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CustomIcon(IconType.ArrowBack, color = AppColors.TextPrimary)
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Card(
                colors = CardDefaults.cardColors(containerColor = AppColors.CardSurface.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = "Root: $currentRootId",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = AppColors.TextPrimary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun NodeSizeConfigSheet(
    nodeSizeFactor: Float,
    onNodeSizeChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Configuration", style = MaterialTheme.typography.headlineSmall, color = AppColors.TextPrimary)
            IconButton(onClick = onDismiss) { CustomIcon(IconType.Close, color = AppColors.TextPrimary) }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text("Node Size", style = MaterialTheme.typography.labelLarge, color = AppColors.TextSecondary)
        Slider(value = nodeSizeFactor, onValueChange = onNodeSizeChange, valueRange = 0.5f..2.5f, steps = 9)
        Text(
            text = nodeSizeFactor.toString(),
            modifier = Modifier.align(Alignment.End),
            style = MaterialTheme.typography.labelMedium,
            color = AppColors.TextSecondary
        )
    }
}
