package com.example.stancetrees.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stancetrees.shared.Node
import com.example.stancetrees.ui.theme.AppColors
import com.example.stancetrees.ui.theme.CustomIcon
import com.example.stancetrees.ui.theme.IconType

//------------------------------------------------------------------#
//                        NodeDetailsSheet                          #
//----Responsabilidad:----------------------------------------------#
//    - Mostrar el panel inferior con metadata, argumento, postura, #
//      opiniones mas votadas y topicos enlazados de un nodo        #
//------------------------------------------------------------------#

@Composable
fun NodeDetailsSheetContent(
    node: Node,
    onDismiss: () -> Unit,
    onTopicClick: (Int) -> Unit,
    onViewItemsClick: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        NodeSheetHeader(onDismiss = onDismiss)
        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = AppColors.TextSecondary.copy(alpha = 0.2f))
        Spacer(modifier = Modifier.height(16.dp))

        NodeMetadataRows(node = node)
        DetailSection("Argument", node.argument)
        DetailSection("Most Voted Opinion 1", node.op1)
        DetailSection("Most Voted Opinion 2", node.op2)
        DetailSection("Most Voted Opinion 3", node.op3)

        node.topics?.takeIf { it.isNotEmpty() }?.let { topics ->
            LinkedTopicsSection(topics = topics, onTopicClick = onTopicClick)
        }

        Spacer(modifier = Modifier.height(24.dp))
        NodeSheetActions(nodeId = node.id, onViewItemsClick = onViewItemsClick, onDismiss = onDismiss)
    }
}

@Composable
private fun NodeSheetHeader(onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Node Details", style = MaterialTheme.typography.headlineSmall, color = AppColors.TextPrimary)
        IconButton(onClick = onDismiss) {
            CustomIcon(IconType.Close, color = AppColors.TextPrimary)
        }
    }
}

@Composable
private fun NodeMetadataRows(node: Node) {
    DetailRow("ID", node.id.toString())
    DetailRow("Type", node.type)
    DetailRow("Name", node.name)
    if (node.type == "leaf") {
        DetailRow("Distance", node.distance?.toString())
        DetailRow("Stance", node.stance)
    } else {
        DetailRow("Left Child", node.child_left_name)
        DetailRow("Right Child", node.child_right_name)
        DetailRow("Color Value", node.color?.toString())
    }
}

@Composable
private fun LinkedTopicsSection(topics: List<Int>, onTopicClick: (Int) -> Unit) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text("Topics", style = MaterialTheme.typography.labelLarge, color = AppColors.AccentPurple)
        Spacer(modifier = Modifier.height(8.dp))
        val annotated = buildAnnotatedString {
            topics.forEachIndexed { index, topicId ->
                val link = LinkAnnotation.Clickable(tag = "topic_$topicId") {
                    onTopicClick(topicId)
                }
                withLink(link) {
                    withStyle(SpanStyle(color = AppColors.TextPrimary, fontWeight = FontWeight.Medium)) {
                        append(topicId.toString())
                    }
                }
                if (index < topics.lastIndex) {
                    withStyle(SpanStyle(color = AppColors.TextPrimary)) { append(", ") }
                }
            }
        }
        Text(text = annotated, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun NodeSheetActions(nodeId: Int, onViewItemsClick: (Int) -> Unit, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = { onViewItemsClick(nodeId) },
            border = BorderStroke(1.dp, AppColors.AccentTeal),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.AccentTeal)
        ) {
            Text("View Node Elements", fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.AccentTeal, contentColor = Color.Black)
        ) {
            Text("Close", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun DetailRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.TextSecondary,
            modifier = Modifier.width(95.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.TextPrimary,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun DetailSection(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = AppColors.AccentPurple)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = AppColors.TextPrimary, lineHeight = 20.sp)
    }
}
