package com.example.stancetrees.ui.screens.stage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.stancetrees.domain.csv.CsvConfig
import com.example.stancetrees.state.StageSelectorController
import com.example.stancetrees.state.StageSelectorState
import com.example.stancetrees.ui.components.MappingChip
import com.example.stancetrees.ui.components.SimpleDropdown
import com.example.stancetrees.ui.theme.AppColors

//------------------------------------------------------------------#
//                        CsvMappingDialog                          #
//----Responsabilidad:----------------------------------------------#
//    - Permitir al usuario asignar las columnas del CSV (texto,    #
//      postura, geolocalizacion y tweet_id) antes de subirlo       #
//------------------------------------------------------------------#

@Composable
fun CsvMappingDialog(
    config: CsvConfig,
    state: StageSelectorState,
    controller: StageSelectorController,
    onDismiss: () -> Unit
) {
    val textOptions = config.headers
    val optionalOptions = listOf("None") + config.headers
    val needsStanceTopic = state.currentActiveStage == 1 && state.selectedStanceCol == null
    val canConfirm = state.selectedTextCol.isNotEmpty() &&
        (!state.isTwitterDataset || !state.selectedTweetIdCol.isNullOrEmpty()) &&
        (!needsStanceTopic || state.stanceTarget.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Configure Dataset Columns",
                style = MaterialTheme.typography.headlineSmall,
                color = AppColors.TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Map the columns of your CSV file to process the dataset correctly.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.TextSecondary
                )
                SimpleDropdown(
                    label = "Text Column (Required)",
                    options = textOptions,
                    selected = state.selectedTextCol,
                    onSelected = { state.selectedTextCol = it }
                )
                TwitterMappingToggle(state = state, options = textOptions)
                SimpleDropdown(
                    label = "Stance Column (Optional)",
                    options = optionalOptions,
                    selected = state.selectedStanceCol ?: "None",
                    onSelected = { selected ->
                        val col = if (selected == "None") null else selected
                        controller.selectStanceColumn(col, config)
                    }
                )
                val selectedStance = state.selectedStanceCol
                if (selectedStance != null) {
                    StanceValuesSection(uniqueValues = config.colSamples[selectedStance].orEmpty(), state = state)
                } else {
                    DebateTopicSection(state = state, isRequired = needsStanceTopic)
                }
                GeoColumnsRow(optionalOptions = optionalOptions, state = state)
            }
        },
        confirmButton = {
            Button(
                onClick = { controller.confirmCsvMapping(config) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.AccentTeal,
                    contentColor = Color.Black
                ),
                enabled = canConfirm,
                shape = RoundedCornerShape(12.dp)
            ) { Text("Generate Tree", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = AppColors.TextSecondary) }
        },
        containerColor = AppColors.CardSurface.copy(alpha = 0.85f),
        titleContentColor = AppColors.TextPrimary,
        textContentColor = AppColors.TextSecondary,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
    )
}

@Composable
private fun TwitterMappingToggle(state: StageSelectorState, options: List<String>) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Contains Twitter/X Tweets",
                style = MaterialTheme.typography.titleMedium,
                color = AppColors.TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Enable to render lazy-loaded native tweet elements and detect deletions.",
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.TextSecondary
            )
        }
        Switch(
            checked = state.isTwitterDataset,
            onCheckedChange = { state.isTwitterDataset = it },
            colors = SwitchDefaults.colors(
                checkedThumbColor = AppColors.AccentTeal,
                checkedTrackColor = AppColors.AccentTeal.copy(alpha = 0.4f),
                uncheckedThumbColor = AppColors.TextSecondary,
                uncheckedTrackColor = AppColors.SurfaceContainer
            )
        )
    }
    if (state.isTwitterDataset) {
        SimpleDropdown(
            label = "Tweet ID Column (Required for Twitter)",
            options = options,
            selected = state.selectedTweetIdCol ?: "Select Column...",
            onSelected = { state.selectedTweetIdCol = it }
        )
    }
}

@Composable
private fun StanceValuesSection(uniqueValues: List<String>, state: StageSelectorState) {
    Column {
        Text(
            text = "Stance Values Mapping",
            style = MaterialTheme.typography.titleMedium,
            color = AppColors.TextPrimary,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Assign how unique values map to Pro / Anti categories:",
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.SurfaceContainer.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                .border(1.dp, AppColors.TextSecondary.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (uniqueValues.isEmpty()) {
                Text(
                    text = "No sample values found.",
                    color = AppColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                uniqueValues.forEach { rawValue ->
                    StanceMappingRow(
                        rawValue = rawValue,
                        currentMapping = state.stanceValuesMap[rawValue] ?: "Neutral",
                        onSelect = { state.stanceValuesMap[rawValue] = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun StanceMappingRow(rawValue: String, currentMapping: String, onSelect: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = rawValue,
            color = AppColors.TextPrimary,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MappingChip("Pro", currentMapping == "Pro") { onSelect("Pro") }
            MappingChip("Anti", currentMapping == "Anti") { onSelect("Anti") }
            MappingChip("Neutral", currentMapping == "Neutral") { onSelect("Neutral") }
        }
    }
}

@Composable
private fun DebateTopicSection(state: StageSelectorState, isRequired: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = if (isRequired) "Debate Topic (Required)" else "Debate Topic (Optional - Auto Stance)",
            style = MaterialTheme.typography.titleMedium,
            color = AppColors.TextPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Without a stance column, the server classifies Pro / Anti / Neutral automatically for this topic.",
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.TextSecondary
        )
        OutlinedTextField(
            value = state.stanceTarget,
            onValueChange = { state.stanceTarget = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("e.g. Climate change, Nuclear energy...", color = AppColors.TextSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = AppColors.TextPrimary,
                unfocusedTextColor = AppColors.TextPrimary,
                focusedBorderColor = AppColors.AccentTeal,
                unfocusedBorderColor = AppColors.TextSecondary.copy(alpha = 0.3f),
                focusedContainerColor = AppColors.SurfaceContainer.copy(alpha = 0.4f),
                unfocusedContainerColor = AppColors.SurfaceContainer.copy(alpha = 0.4f),
                cursorColor = AppColors.AccentTeal
            )
        )
    }
}

@Composable
private fun GeoColumnsRow(optionalOptions: List<String>, state: StageSelectorState) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SimpleDropdown(
            label = "Latitude (Optional)",
            options = optionalOptions,
            selected = state.selectedLatCol ?: "None",
            onSelected = { state.selectedLatCol = if (it == "None") null else it },
            modifier = Modifier.weight(1f)
        )
        SimpleDropdown(
            label = "Longitude (Optional)",
            options = optionalOptions,
            selected = state.selectedLonCol ?: "None",
            onSelected = { state.selectedLonCol = if (it == "None") null else it },
            modifier = Modifier.weight(1f)
        )
    }
}
