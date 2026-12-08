package com.example.stancetrees.ui.screens.stage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.stancetrees.data.repository.TreeRepository
import com.example.stancetrees.state.StageData
import com.example.stancetrees.state.StageSelectorController
import com.example.stancetrees.state.StageSelectorState
import com.example.stancetrees.ui.theme.AppColors
import io.github.vinceglb.filekit.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.core.PickerType
import kotlinx.coroutines.launch
import stancetrees.composeapp.generated.resources.Res
import stancetrees.composeapp.generated.resources.stage_1
import stancetrees.composeapp.generated.resources.stage_2
import stancetrees.composeapp.generated.resources.stage_3
import stancetrees.composeapp.generated.resources.stage_4

//------------------------------------------------------------------#
//                      StageSelectorScreen                         #
//----Responsabilidad:----------------------------------------------#
//    - Presentar las etapas de entrada al pipeline y orquestar la  #
//      seleccion de archivos CSV o ZIP delegando en su controlador #
//------------------------------------------------------------------#

private val pipelineStages = listOf(
    StageData(
        number = 1,
        title = "Stance Detection",
        shortDesc = "Labeling & Prediction",
        requirements = "Required Input: A raw .csv file containing unstructured text entries.",
        img = Res.drawable.stage_1
    ),
    StageData(
        number = 2,
        title = "Topic Modeling",
        shortDesc = "Semantic clustering",
        requirements = "Required Input: A structured dataset containing text arguments.",
        img = Res.drawable.stage_2
    ),
    StageData(
        number = 3,
        title = "Argument Synthesis",
        shortDesc = "LLM Generation",
        requirements = "Required Input: A text corpus segmented into distinct semantic topics.",
        img = Res.drawable.stage_3
    ),
    StageData(
        number = 4,
        title = "Stance Tree Construct",
        shortDesc = "Global opinion synthesis",
        requirements = "Required Input: Topic-segmented text enriched with synthesized arguments.",
        img = Res.drawable.stage_4
    )
)

@Composable
fun StageSelectorScreen(
    userId: String,
    repository: TreeRepository,
    onStageSelected: (Int) -> Unit,
    onProcessingStarted: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val state = remember { StageSelectorState() }
    val controller = remember(repository, userId) {
        StageSelectorController(state, repository, userId, scope, onProcessingStarted)
    }

    val csvPickerLauncher = rememberFilePickerLauncher(
        type = PickerType.File(extensions = listOf("csv")),
        title = "Select Dataset (CSV)"
    ) { file ->
        file?.let { picked ->
            val forceAutoStance = state.currentActiveStage == 1
            scope.launch { controller.prepareCsvMapping(picked.name, picked.readBytes(), forceAutoStance) }
        }
    }

    val zipPickerLauncher = rememberFilePickerLauncher(
        type = PickerType.File(extensions = listOf("zip")),
        title = "Select Files (ZIP)"
    ) { file ->
        file?.let { picked ->
            scope.launch { controller.processFile(picked.readBytes(), picked.name, state.currentActiveStage) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(AppColors.BackgroundStart, AppColors.BackgroundEnd)))
    ) {
        StagesLayout(onCardClick = { state.selectedStageForDialog = it })

        state.selectedStageForDialog?.let { stage ->
            StageInfoDialog(
                stage = stage,
                onDismiss = { state.selectedStageForDialog = null },
                onConfirm = {
                    val stageNum = stage.number
                    state.currentActiveStage = stageNum
                    when (stageNum) {
                        1, 2 -> csvPickerLauncher.launch()
                        3, 4 -> zipPickerLauncher.launch()
                        else -> onStageSelected(stageNum)
                    }
                    state.selectedStageForDialog = null
                }
            )
        }

        if (state.isLoading) {
            StageUploadLoadingOverlay(message = state.loadingMessage, progress = state.uploadProgress)
        }

        state.errorMessage?.let { msg ->
            StageErrorDialog(message = msg, onDismiss = { state.errorMessage = null })
        }

        state.parsedCsvConfig?.let { config ->
            CsvMappingDialog(
                config = config,
                state = state,
                controller = controller,
                onDismiss = { state.parsedCsvConfig = null }
            )
        }
    }
}

@Composable
private fun StagesLayout(onCardClick: (StageData) -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth > 900.dp
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier.fillMaxSize().padding(top = 40.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "Pipeline Workflow",
                style = MaterialTheme.typography.headlineLarge,
                color = AppColors.TextPrimary,
                fontWeight = FontWeight.ExtraBold
            )

            if (isWideScreen) {
                Row(modifier = Modifier.horizontalScroll(scrollState).padding(horizontal = 32.dp)) {
                    pipelineStages.forEachIndexed { index, stage ->
                        DarkStageCard(stage, Modifier.width(280.dp)) { onCardClick(stage) }
                        if (index < pipelineStages.lastIndex) ConnectorArrow(isHorizontal = true)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .widthIn(max = 500.dp)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 24.dp)
                ) {
                    pipelineStages.forEachIndexed { index, stage ->
                        DarkStageCard(stage, Modifier.fillMaxWidth()) { onCardClick(stage) }
                        if (index < pipelineStages.lastIndex) ConnectorArrow(isHorizontal = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun StageErrorDialog(message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        title = { Text("Error", color = Color.Red) },
        text = { Text(message, color = AppColors.TextPrimary) },
        confirmButton = { Button(onClick = onDismiss) { Text("OK") } },
        containerColor = AppColors.CardSurface.copy(alpha = 0.85f)
    )
}
