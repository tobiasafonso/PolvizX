package com.example.stancetrees.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.stancetrees.data.model.CsvMappingConfig
import com.example.stancetrees.data.repository.TreeRepository
import com.example.stancetrees.domain.csv.CsvConfig
import com.example.stancetrees.domain.csv.CsvDatasetParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource

//------------------------------------------------------------------#
//                     StageSelectorController                      #
//----Responsabilidad:----------------------------------------------#
//    - Administrar la seleccion de etapa del pipeline, el mapeo de #
//      columnas CSV y la subida de datasets al backend             #
//------------------------------------------------------------------#

data class StageData(
    val number: Int,
    val title: String,
    val shortDesc: String,
    val requirements: String,
    val img: DrawableResource
)

class StageSelectorState {
    var selectedStageForDialog by mutableStateOf<StageData?>(null)
    var isLoading by mutableStateOf(false)
    var loadingMessage by mutableStateOf("")
    var errorMessage by mutableStateOf<String?>(null)
    var uploadProgress by mutableStateOf<Float?>(null)
    var currentActiveStage by mutableStateOf(0)

    var parsedCsvConfig by mutableStateOf<CsvConfig?>(null)
    var selectedTextCol by mutableStateOf("")
    var selectedStanceCol by mutableStateOf<String?>(null)
    var selectedLatCol by mutableStateOf<String?>(null)
    var selectedLonCol by mutableStateOf<String?>(null)
    val stanceValuesMap = mutableStateMapOf<String, String>()
    var stanceTarget by mutableStateOf("")
    var isTwitterDataset by mutableStateOf(false)
    var selectedTweetIdCol by mutableStateOf<String?>(null)
}

class StageSelectorController(
    private val state: StageSelectorState,
    private val repository: TreeRepository,
    private val userId: String,
    private val scope: CoroutineScope,
    private val onProcessingStarted: (String) -> Unit
) {
    // Analiza encabezados del CSV seleccionado y preconfigura los mapeos sugeridos
    fun prepareCsvMapping(fileName: String, fileBytes: ByteArray, forceAutoStance: Boolean = false) {
        val config = CsvDatasetParser.parseHeadersAndSamples(fileName, fileBytes)
        val detected = CsvDatasetParser.detectDefaultColumns(config)

        state.stanceValuesMap.clear()
        if (!forceAutoStance) {
            state.stanceValuesMap.putAll(detected.inferredStances)
        }
        state.selectedTextCol = detected.textColumn
        state.selectedStanceCol = if (forceAutoStance) null else detected.stanceColumn
        state.stanceTarget = ""
        state.selectedLatCol = detected.latitudeColumn
        state.selectedLonCol = detected.longitudeColumn
        state.selectedTweetIdCol = detected.tweetIdColumn
        state.isTwitterDataset = detected.isTwitterDataset
        state.parsedCsvConfig = config
    }

    // Actualiza la columna de postura elegida y recalcula el mapa de etiquetas Pro/Anti/Neutral
    fun selectStanceColumn(columnName: String?, config: CsvConfig) {
        state.selectedStanceCol = columnName
        state.stanceValuesMap.clear()
        val samples = columnName?.let { config.colSamples[it] }.orEmpty()
        state.stanceValuesMap.putAll(CsvDatasetParser.inferStanceMappings(samples))
    }

    // Construye el DTO de configuracion y dispara la carga al servidor
    fun confirmCsvMapping(config: CsvConfig) {
        val proValues = state.stanceValuesMap.filterValues { it == "Pro" }.keys.toList()
        val antiValues = state.stanceValuesMap.filterValues { it == "Anti" }.keys.toList()
        val resolvedTarget = if (state.selectedStanceCol == null) {
            state.stanceTarget.trim().ifEmpty { null }
        } else {
            null
        }
        val mappingConfig = CsvMappingConfig(
            textColumn = state.selectedTextCol,
            stanceColumn = state.selectedStanceCol,
            latitudeColumn = state.selectedLatCol,
            longitudeColumn = state.selectedLonCol,
            proValues = proValues,
            antiValues = antiValues,
            isTwitterDataset = state.isTwitterDataset,
            tweetIdColumn = if (state.isTwitterDataset) state.selectedTweetIdCol else null,
            stanceTarget = resolvedTarget
        )
        val targetStage = if (resolvedTarget != null) 1 else 2
        state.parsedCsvConfig = null
        processFile(config.fileBytes, config.fileName, stage = targetStage, columnMapping = mappingConfig)
    }

    fun processFile(
        fileBytes: ByteArray,
        fileName: String,
        stage: Int,
        columnMapping: CsvMappingConfig? = null
    ) {
        scope.launch {
            try {
                state.isLoading = true
                state.uploadProgress = 0f
                state.loadingMessage = stageUploadMessage(stage)

                val uploadResponse = repository.uploadDataset(
                    fileBytes = fileBytes,
                    fileName = fileName,
                    userId = userId,
                    stage = stage,
                    columnMapping = columnMapping,
                    onUploadProgress = { progress -> state.uploadProgress = progress }
                )
                state.isLoading = false
                onProcessingStarted(uploadResponse.task_id)
            } catch (e: Exception) {
                state.errorMessage = e.message ?: "Failed to upload dataset."
                state.isLoading = false
            }
        }
    }

    private fun stageUploadMessage(stage: Int): String = when (stage) {
        1 -> "Uploading dataset for stance detection..."
        2 -> "Uploading raw dataset..."
        3 -> "Uploading pre-calculated topics..."
        4 -> "Importing final tree..."
        else -> "Processing..."
    }
}
