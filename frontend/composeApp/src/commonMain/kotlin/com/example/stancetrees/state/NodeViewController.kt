package com.example.stancetrees.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.stancetrees.data.model.NodeItemsResponse
import com.example.stancetrees.data.model.OEmbedResult
import com.example.stancetrees.data.model.TreeReference
import com.example.stancetrees.data.repository.TreeRepository
import com.example.stancetrees.shared.Node
import com.example.stancetrees.shared.NodeResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

//------------------------------------------------------------------#
//                       NodeViewController                         #
//----Responsabilidad:----------------------------------------------#
//    - Controlar la navegacion jerarquica por subarboles internos  #
//      y la carga de detalles y opiniones de cada nodo             #
//------------------------------------------------------------------#

sealed class NodeViewUiState {
    object Loading : NodeViewUiState()
    data class Error(val message: String) : NodeViewUiState()
    data class Success(val response: NodeResponse) : NodeViewUiState()
}

class NodeViewState(initialRootId: Int) {
    val rootIdHistory = mutableStateListOf(initialRootId)
    var selectedNodeId by mutableStateOf(initialRootId)
    var uiState by mutableStateOf<NodeViewUiState>(NodeViewUiState.Loading)
    var nodeSizeFactor by mutableStateOf(1.0f)
    var showNodeInfoSheet by mutableStateOf(false)
    var showConfigSheet by mutableStateOf(false)
    var showNodeItemsDialog by mutableStateOf(false)
    var inspectedNode by mutableStateOf<Node?>(null)
    var actionError by mutableStateOf<String?>(null)
    var levels by mutableStateOf("")

    var itemsLoading by mutableStateOf(false)
    var nodeItems by mutableStateOf<NodeItemsResponse?>(null)
    var itemsError by mutableStateOf<String?>(null)
    val oEmbedCache = mutableStateMapOf<String, OEmbedResult>()

    val currentRootId: Int get() = rootIdHistory.last()
}

class NodeViewController(
    private val state: NodeViewState,
    private val repository: TreeRepository,
    private val tree: TreeReference,
    private val scope: CoroutineScope
) {
    fun fetchTreeData(id: Int, levelsToFetch: String) {
        if (levelsToFetch.isBlank() || levelsToFetch.toIntOrNull() == null) return
        scope.launch {
            state.uiState = NodeViewUiState.Loading
            try {
                val response = repository.getNodeHierarchy(tree, id, levelsToFetch)
                state.selectedNodeId = id
                state.uiState = NodeViewUiState.Success(response)
            } catch (e: Exception) {
                state.uiState = NodeViewUiState.Error(e.message ?: "Failed to load hierarchy.")
            }
        }
    }

    fun handleNodeClick(nodeId: Int) {
        state.selectedNodeId = nodeId
        if (nodeId == state.currentRootId) return
        scope.launch {
            try {
                val nodeInfo = repository.getNodeHierarchy(tree, nodeId)
                if (nodeInfo.root.type == "internal") {
                    state.rootIdHistory.add(nodeId)
                }
            } catch (e: Exception) {
                state.actionError = e.message ?: "Could not expand node #$nodeId."
            }
        }
    }

    fun inspectNode(id: Int) {
        scope.launch {
            try {
                val response = repository.getNodeHierarchy(tree, id)
                state.inspectedNode = response.root
                state.showNodeInfoSheet = true
            } catch (e: Exception) {
                state.actionError = e.message ?: "Could not load details for node #$id."
            }
        }
    }

    fun fetchNodeItems(nodeId: Int) {
        scope.launch {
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

    fun navigateBackHistory(onExitNodeView: () -> Unit) {
        if (state.rootIdHistory.size > 1) {
            state.rootIdHistory.removeAt(state.rootIdHistory.lastIndex)
        } else {
            onExitNodeView()
        }
    }
}
