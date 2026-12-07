package com.example.stancetrees.ui.screens.stage

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.stancetrees.state.StageData
import com.example.stancetrees.ui.theme.AppColors
import org.jetbrains.compose.resources.painterResource

//------------------------------------------------------------------#
//                           StageCards                             #
//----Responsabilidad:----------------------------------------------#
//    - Proveer las tarjetas, conectores, dialogos de requisitos y  #
//      overlay de subida de archivos para StageSelectorScreen      #
//------------------------------------------------------------------#

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DarkStageCard(data: StageData, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cardAccent = if (data.number % 2 == 0) AppColors.AccentTeal else AppColors.AccentPurple
    Card(
        onClick = onClick,
        modifier = modifier
            .padding(4.dp)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.CardSurface.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(cardAccent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${data.number}",
                        color = cardAccent,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = data.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .height(110.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AppColors.SurfaceContainer.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(data.img),
                    contentDescription = null,
                    modifier = Modifier.padding(12.dp).fillMaxHeight(),
                    contentScale = ContentScale.Fit
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = data.shortDesc.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = cardAccent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ConnectorArrow(isHorizontal: Boolean) {
    val rotation = if (isHorizontal) -90f else 0f
    Box(modifier = Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(24.dp).rotate(rotation)) {
            val path = Path().apply {
                moveTo(size.width * 0.2f, size.height * 0.35f)
                lineTo(size.width * 0.5f, size.height * 0.65f)
                lineTo(size.width * 0.8f, size.height * 0.35f)
            }
            drawPath(
                path = path,
                color = AppColors.TextSecondary.copy(alpha = 0.5f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
fun StageInfoDialog(stage: StageData, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val dialogAccent = if (stage.number % 2 == 0) AppColors.AccentTeal else AppColors.AccentPurple
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        icon = { StageInfoIcon(color = dialogAccent) },
        title = {
            Text(
                text = "${stage.number}. ${stage.title}",
                style = MaterialTheme.typography.headlineSmall,
                color = AppColors.TextPrimary
            )
        },
        text = {
            Column {
                Text(
                    text = "Requirements",
                    style = MaterialTheme.typography.labelLarge,
                    color = dialogAccent,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(stage.requirements, style = MaterialTheme.typography.bodyLarge, color = AppColors.TextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = dialogAccent, contentColor = Color.Black)
            ) {
                Text(if (stage.number == 2) "Select File & Upload" else "Proceed", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = AppColors.TextSecondary) }
        },
        containerColor = AppColors.CardSurface.copy(alpha = 0.85f),
        titleContentColor = AppColors.TextPrimary,
        textContentColor = AppColors.TextSecondary
    )
}

@Composable
private fun StageInfoIcon(color: Color) {
    Box(modifier = Modifier.size(32.dp).border(2.dp, color, CircleShape), contentAlignment = Alignment.Center) {
        Text("i", color = color, fontWeight = FontWeight.Bold, fontSize = 18.sp, fontFamily = FontFamily.Serif)
    }
}

@Composable
fun StageUploadLoadingOverlay(message: String, progress: Float? = null) {
    Dialog(onDismissRequest = {}) {
        Card(
            colors = CardDefaults.cardColors(containerColor = AppColors.CardSurface.copy(alpha = 0.85f)),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.padding(16.dp).border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
        ) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (progress != null) {
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.headlineMedium,
                        color = AppColors.AccentPurple,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        color = AppColors.AccentPurple,
                        trackColor = AppColors.SurfaceContainer.copy(alpha = 0.3f)
                    )
                } else {
                    CircularProgressIndicator(color = AppColors.AccentPurple)
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = AppColors.TextPrimary,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
