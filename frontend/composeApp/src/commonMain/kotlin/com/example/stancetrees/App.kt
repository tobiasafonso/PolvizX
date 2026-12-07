package com.example.stancetrees

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.stancetrees.config.HttpClientFactory
import com.example.stancetrees.data.auth.AuthRepository
import com.example.stancetrees.data.auth.GoogleAuthService
import com.example.stancetrees.data.repository.HttpTreeRepository
import com.example.stancetrees.data.repository.HttpTweetOEmbedService
import com.example.stancetrees.data.repository.TreeRepository
import com.example.stancetrees.data.repository.TweetOEmbedService
import com.example.stancetrees.state.AppNavigationController
import com.example.stancetrees.state.AppScreen
import com.example.stancetrees.state.AppState
import com.example.stancetrees.ui.components.CustomTopBar
import com.example.stancetrees.ui.components.LoadingOverlay
import com.example.stancetrees.ui.screens.entry.EntryScreen
import com.example.stancetrees.ui.screens.list.StanceTreeListScreen
import com.example.stancetrees.ui.screens.login.LoginScreen
import com.example.stancetrees.ui.screens.node.NodeViewScreen
import com.example.stancetrees.ui.screens.processing.ProcessingScreen
import com.example.stancetrees.ui.screens.stage.StageSelectorScreen
import com.example.stancetrees.ui.theme.AppColors
import com.example.stancetrees.ui.theme.PolvizColorScheme

//------------------------------------------------------------------#
//                              App                                 #
//----Responsabilidad:----------------------------------------------#
//    - Arranca la app y maneja el cambio entre pantallas           #
//------------------------------------------------------------------#

@Composable
fun App(
    userId: String?,
    onLogout: () -> Unit,
    onLoginSuccess: () -> Unit = {},
    authRepository: AuthRepository,
    googleAuthService: GoogleAuthService
) {
    val httpClient = remember { HttpClientFactory.create() }
    DisposableEffect(httpClient) {
        onDispose { httpClient.close() }
    }

    val repository: TreeRepository = remember(httpClient) { HttpTreeRepository(httpClient) }
    val oEmbedService: TweetOEmbedService = remember(httpClient) { HttpTweetOEmbedService(httpClient) }

    MaterialTheme(colorScheme = PolvizColorScheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (userId == null) {
                LoginScreen(
                    authRepository = authRepository,
                    googleAuthService = googleAuthService,
                    onLoginSuccess = onLoginSuccess
                )
            } else {
                AuthenticatedAppContent(
                    userId = userId,
                    repository = repository,
                    oEmbedService = oEmbedService,
                    onLogout = onLogout
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedAppContent(
    userId: String,
    repository: TreeRepository,
    oEmbedService: TweetOEmbedService,
    onLogout: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val state = remember(userId) { AppState() }
    val navController = remember(repository, userId) {
        AppNavigationController(state, repository, userId, scope)
    }

    state.visualError?.let { errorMsg ->
        AlertDialog(
            onDismissRequest = { navController.dismissVisualError() },
            containerColor = AppColors.CardSurface,
            title = { Text("Error", color = AppColors.ErrorRed) },
            text = { Text(errorMsg, color = AppColors.TextPrimary) },
            confirmButton = { Button(onClick = { navController.dismissVisualError() }) { Text("OK") } }
        )
    }

    when (state.currentScreen) {
        AppScreen.PROCESSING -> {
            state.activeTaskId?.let { taskId ->
                ProcessingScreen(
                    taskId = taskId,
                    repository = repository,
                    onProcessingFinished = { navController.finishProcessing() }
                )
            }
        }
        else -> {
            Scaffold(
                topBar = {
                    CustomTopBar(
                        currentScreen = state.currentScreen,
                        onBack = { navController.navigateBack() },
                        onLogout = onLogout
                    )
                },
                containerColor = Color.Transparent
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    AppScreenRouter(state, navController, repository, oEmbedService, userId)
                }
            }
        }
    }
}

@Composable
private fun AppScreenRouter(
    state: AppState,
    navController: AppNavigationController,
    repository: TreeRepository,
    oEmbedService: TweetOEmbedService,
    userId: String
) {
    when (state.currentScreen) {
        AppScreen.LIST -> {
            Box(modifier = Modifier.fillMaxSize()) {
                StanceTreeListScreen(
                    userId = userId,
                    repository = repository,
                    onNavigateToCreate = { navController.navigateToCreate() },
                    onVisualizeClick = { fileName, source -> navController.visualizeTree(fileName, source) }
                )
                if (state.isLoadingVisual) LoadingOverlay("Loading visualization...")
            }
        }
        AppScreen.CREATE -> {
            StageSelectorScreen(
                userId = userId,
                repository = repository,
                onStageSelected = {},
                onProcessingStarted = { taskId -> navController.startProcessing(taskId) }
            )
        }
        AppScreen.VISUALIZE -> {
            val visualData = state.visualData
            val tree = state.selectedTree
            if (visualData != null && tree != null) {
                EntryScreen(
                    tree = tree,
                    repository = repository,
                    oEmbedService = oEmbedService,
                    data = visualData,
                    onBack = { navController.navigateBack() },
                    onNavigateToNodeView = { nodeId -> navController.navigateToNodeDetail(nodeId) },
                    initialZoomNodeId = state.initialZoomNodeId
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No data") }
            }
        }
        AppScreen.NODE_DETAIL -> {
            val visualData = state.visualData
            val tree = state.selectedTree
            if (visualData != null && tree != null && state.selectedNodeId != -1) {
                NodeViewScreen(
                    tree = tree,
                    repository = repository,
                    oEmbedService = oEmbedService,
                    initialRootId = state.selectedNodeId,
                    onBack = { navController.navigateBack() },
                    treeVisualData = visualData,
                    onNavigateToEntry = { nodeId -> navController.navigateToEntryWithNode(nodeId) }
                )
            }
        }
        AppScreen.PROCESSING -> Unit
    }
}
