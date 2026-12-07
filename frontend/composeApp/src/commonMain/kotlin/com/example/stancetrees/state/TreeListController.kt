package com.example.stancetrees.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.stancetrees.data.model.TreeReference
import com.example.stancetrees.data.model.TreeSource
import com.example.stancetrees.data.repository.TreeRepository
import com.example.stancetrees.platform.saveFileToDownloads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

//------------------------------------------------------------------#
//                       TreeListController                         #
//----Responsabilidad:----------------------------------------------#
//    - Coordinar la carga de arboles privados y comunitarios,      #
//      descargas, renombrado y publicacion desde la capa de Datos  #
//------------------------------------------------------------------#

class StanceTreeListState {
    var selectedTab by mutableStateOf(0)
    var treeFiles by mutableStateOf<List<String>>(emptyList())
    var publicSet by mutableStateOf<Set<String>>(emptySet())
    var isLoading by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var snackbarMessage by mutableStateOf<String?>(null)
    var showRenameDialog by mutableStateOf(false)
    var fileToRename by mutableStateOf("")
    var newNameInput by mutableStateOf("")

    val currentSource: TreeSource
        get() = if (selectedTab == 0) TreeSource.PRIVATE else TreeSource.PUBLIC

    fun openRenameDialog(fileName: String) {
        fileToRename = fileName
        newNameInput = fileName.removeSuffix(".zip")
        showRenameDialog = true
    }
}

class StanceTreeListController(
    private val state: StanceTreeListState,
    private val repository: TreeRepository,
    private val userId: String,
    private val scope: CoroutineScope
) {
    // Carga el catalogo de arboles privados o publicos sin duplicar peticiones
    fun loadTrees() {
        scope.launch {
            state.isLoading = true
            state.errorMessage = null
            try {
                val publicTrees = repository.getPublicTrees()
                state.publicSet = publicTrees.toSet()
                state.treeFiles = if (state.selectedTab == 0) {
                    repository.getUserTrees(userId)
                } else {
                    publicTrees
                }
            } catch (e: Exception) {
                state.errorMessage = e.message ?: "Failed to load trees."
            } finally {
                state.isLoading = false
            }
        }
    }

    fun downloadTree(fileName: String) {
        scope.launch {
            try {
                state.snackbarMessage = "Downloading..."
                val tree = TreeReference(userId, fileName, state.currentSource)
                val bytes = repository.downloadTree(tree)
                saveFileToDownloads(fileName, bytes)
                state.snackbarMessage = "Downloaded"
            } catch (e: Exception) {
                state.snackbarMessage = e.message ?: "Failed to download file."
            }
        }
    }

    fun togglePublish(fileName: String, currentlyPublished: Boolean) {
        scope.launch {
            try {
                if (currentlyPublished) {
                    repository.unpublishTree(userId, fileName)
                    state.publicSet = state.publicSet - fileName
                    state.snackbarMessage = "Now is private"
                } else {
                    repository.publishTree(userId, fileName)
                    state.publicSet = state.publicSet + fileName
                    state.snackbarMessage = "Now is public"
                }
            } catch (e: Exception) {
                state.snackbarMessage = e.message ?: "Failed to update visibility."
            }
        }
    }

    fun renameTree() {
        scope.launch {
            try {
                repository.renameTree(userId, state.fileToRename, state.newNameInput)
                state.showRenameDialog = false
                loadTrees()
                state.snackbarMessage = "New name saved"
            } catch (e: Exception) {
                state.snackbarMessage = e.message ?: "Failed to save new name."
            }
        }
    }
}
