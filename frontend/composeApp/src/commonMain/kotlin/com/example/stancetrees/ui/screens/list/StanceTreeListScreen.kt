package com.example.stancetrees.ui.screens.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.stancetrees.data.model.TreeSource
import com.example.stancetrees.data.repository.TreeRepository
import com.example.stancetrees.state.StanceTreeListController
import com.example.stancetrees.state.StanceTreeListState
import com.example.stancetrees.ui.theme.AppColors
import kotlinx.coroutines.delay

//------------------------------------------------------------------#
//                      StanceTreeListScreen                        #
//----Responsabilidad:----------------------------------------------#
//    - Mostrar la lista de arboles privados y comunitarios         #
//      consumiendo TreeRepository inyectado desde App              #
//------------------------------------------------------------------#

@Composable
fun StanceTreeListScreen(
    userId: String,
    repository: TreeRepository,
    onNavigateToCreate: () -> Unit,
    onVisualizeClick: (String, TreeSource) -> Unit
) {
    val scope = rememberCoroutineScope()
    val state = remember { StanceTreeListState() }
    val controller = remember(repository, userId) {
        StanceTreeListController(state, repository, userId, scope)
    }

    LaunchedEffect(state.selectedTab, userId) { controller.loadTrees() }
    RenameTreeDialog(state = state, controller = controller)

    Scaffold(
        bottomBar = {
            StanceTreeBottomBar(
                selectedTab = state.selectedTab,
                onTabSelected = { state.selectedTab = it },
                onCreateClick = onNavigateToCreate
            )
        },
        containerColor = Color.Transparent
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(AppColors.BackgroundStart, AppColors.BackgroundEnd)))
                .padding(padding)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Text(
                    text = if (state.selectedTab == 0) "My Stance Trees" else "Community Stance Trees",
                    style = MaterialTheme.typography.headlineLarge,
                    color = AppColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 24.dp)
                )
                TreeListContent(
                    state = state,
                    controller = controller,
                    onVisualizeClick = onVisualizeClick
                )
            }

            state.snackbarMessage?.let { msg ->
                Snackbar(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                    containerColor = AppColors.CardSurface,
                    contentColor = AppColors.TextPrimary
                ) { Text(msg) }
                LaunchedEffect(msg) {
                    delay(3000)
                    state.snackbarMessage = null
                }
            }
        }
    }
}

@Composable
private fun TreeListContent(
    state: StanceTreeListState,
    controller: StanceTreeListController,
    onVisualizeClick: (String, TreeSource) -> Unit
) {
    when {
        state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppColors.AccentOrange)
        }
        state.errorMessage != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(state.errorMessage!!, color = MaterialTheme.colorScheme.error)
        }
        state.treeFiles.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No trees available.", color = AppColors.TextSecondary)
        }
        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(state.treeFiles) { fileName ->
                val isPublished = state.publicSet.contains(fileName)
                TreeItemCard(
                    fileName = fileName,
                    isPublicTab = (state.selectedTab == 1),
                    isPublished = isPublished,
                    onDownload = { controller.downloadTree(fileName) },
                    onVisualize = { onVisualizeClick(fileName, state.currentSource) },
                    onTogglePublish = { controller.togglePublish(fileName, isPublished) },
                    onRename = { state.openRenameDialog(fileName) }
                )
            }
        }
    }
}
