package com.example.stancetrees.ui.screens.processing

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stancetrees.data.repository.TreeRepository
import com.example.stancetrees.state.ProcessingController
import com.example.stancetrees.state.ProcessingScreenState
import com.example.stancetrees.ui.theme.AppColors

//------------------------------------------------------------------#
//                        ProcessingScreen                          #
//----Responsabilidad:----------------------------------------------#
//    - Visualizar el progreso en tiempo real o posicion en cola de #
//      la ejecucion del pipeline en el servidor                    #
//------------------------------------------------------------------#

@Composable
fun ProcessingScreen(
    taskId: String,
    repository: TreeRepository,
    onProcessingFinished: () -> Unit
) {
    val state = remember { ProcessingScreenState() }
    val controller = remember(repository) { ProcessingController(state, repository) }
    val animatedProgress by animateFloatAsState(
        targetValue = state.progress,
        animationSpec = tween(durationMillis = 600),
        label = "progress"
    )

    LaunchedEffect(taskId) {
        controller.monitorTask(taskId, onProcessingFinished)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(AppColors.BackgroundStart, AppColors.BackgroundEnd))),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Text(
                text = "Processing Dataset",
                style = MaterialTheme.typography.headlineMedium,
                color = AppColors.TextPrimary,
                fontWeight = FontWeight.Bold
            )

            if (state.queuePosition != null) {
                QueueWaitingIndicator(position = state.queuePosition!!)
            } else {
                ProgressCircle(progress = animatedProgress, isCompleted = state.isCompleted, isError = state.isError)
            }

            StatusMessageText(state = state)

            if (!state.isError && state.queuePosition == null && !state.isCompleted) {
                LinearProgressBar(progress = animatedProgress)
            }
            if (state.isError) {
                Button(
                    onClick = onProcessingFinished,
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.ErrorRed)
                ) { Text("Go Back", color = Color.White) }
            }
        }
    }
}

@Composable
private fun StatusMessageText(state: ProcessingScreenState) {
    val textColor = when {
        state.isError -> AppColors.ErrorRed
        state.isCompleted -> AppColors.AccentTeal
        else -> AppColors.TextSecondary
    }
    Text(
        text = state.statusMessage,
        style = MaterialTheme.typography.bodyLarge,
        color = textColor,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun ProgressCircle(progress: Float, isCompleted: Boolean, isError: Boolean) {
    val color = when {
        isError -> AppColors.ErrorRed
        isCompleted -> AppColors.AccentTeal
        else -> AppColors.AccentPurple
    }
    Box(contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = { progress },
            modifier = Modifier.size(180.dp),
            color = color,
            strokeWidth = 10.dp,
            trackColor = AppColors.CardSurface.copy(alpha = 0.5f)
        )
        Text(
            text = "${(progress * 100).toInt()}%",
            style = MaterialTheme.typography.displaySmall,
            color = AppColors.TextPrimary,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun QueueWaitingIndicator(position: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(CircleShape)
                .background(AppColors.CardSurface.copy(alpha = 0.5f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("#$position", fontSize = 36.sp, fontWeight = FontWeight.Bold, color = AppColors.AccentPurple)
                Text("in queue", fontSize = 11.sp, color = AppColors.TextSecondary)
            }
        }
        Text(
            text = "Another dataset is being processed.\nYours will start automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.TextSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun LinearProgressBar(progress: Float) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = AppColors.AccentPurple,
            trackColor = AppColors.CardSurface.copy(alpha = 0.5f)
        )
        Text(
            text = "Please keep this window open",
            style = MaterialTheme.typography.labelSmall,
            color = AppColors.TextSecondary.copy(alpha = 0.5f),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}
