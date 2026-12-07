package com.example.stancetrees.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.stancetrees.data.model.TreeReference
import com.example.stancetrees.data.model.TreeSource
import com.example.stancetrees.data.repository.TreeRepository
import com.example.stancetrees.shared.TreeVisualData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

//------------------------------------------------------------------#
//                    AppNavigationController                       #
//----Responsabilidad:----------------------------------------------#
//    - Administrar la pantalla activa y las transiciones entre     #
//      vistas sin acoplar la logica de red al Arbol Composable     #
//------------------------------------------------------------------#

enum class AppScreen { LIST, CREATE, VISUALIZE, NODE_DETAIL, PROCESSING }

class AppState {
    var currentScreen by mutableStateOf(AppScreen.LIST)
    var visualData by mutableStateOf<TreeVisualData?>(null)
    var isLoadingVisual by mutableStateOf(false)
    var visualError by mutableStateOf<String?>(null)
    var selectedNodeId by mutableStateOf(-1)
    var initialZoomNodeId by mutableStateOf(-1)
    var selectedTree by mutableStateOf<TreeReference?>(null)
    var activeTaskId by mutableStateOf<String?>(null)
}

class AppNavigationController(
    private val state: AppState,
    private val repository: TreeRepository,
    private val userId: String,
    private val scope: CoroutineScope
) {
    fun navigateToCreate() {
        state.currentScreen = AppScreen.CREATE
    }

    // Vuelve a la pantalla anterior limpiando datos transitorios cuando corresponde
    fun navigateBack() {
        when (state.currentScreen) {
            AppScreen.CREATE, AppScreen.PROCESSING -> state.currentScreen = AppScreen.LIST
            AppScreen.VISUALIZE -> {
                state.visualData = null
                state.selectedTree = null
                state.initialZoomNodeId = -1
                state.currentScreen = AppScreen.LIST
            }
            AppScreen.NODE_DETAIL -> state.currentScreen = AppScreen.VISUALIZE
            AppScreen.LIST -> Unit
        }
    }

    // Descarga los datos 2D del arbol elegido y abre la pantalla de visualizacion
    fun visualizeTree(fileName: String, source: TreeSource) {
        scope.launch {
            state.isLoadingVisual = true
            state.visualError = null
            try {
                val tree = TreeReference(userId = userId, fileName = fileName, source = source)
                state.selectedTree = tree
                state.initialZoomNodeId = -1
                state.visualData = repository.getTreeVisualData(tree)
                state.currentScreen = AppScreen.VISUALIZE
            } catch (e: Exception) {
                state.visualError = e.message ?: "Failed to load tree visualization."
            } finally {
                state.isLoadingVisual = false
            }
        }
    }

    fun dismissVisualError() {
        state.visualError = null
    }

    fun navigateToNodeDetail(nodeId: Int) {
        state.selectedNodeId = nodeId
        state.currentScreen = AppScreen.NODE_DETAIL
    }

    // Retorna desde NodeView enfocando directamente el nodo seleccionado en EntryScreen
    fun navigateToEntryWithNode(nodeId: Int) {
        state.initialZoomNodeId = nodeId
        state.currentScreen = AppScreen.VISUALIZE
    }

    fun startProcessing(taskId: String) {
        state.activeTaskId = taskId
        state.currentScreen = AppScreen.PROCESSING
    }

    fun finishProcessing() {
        state.activeTaskId = null
        state.currentScreen = AppScreen.LIST
    }
}
