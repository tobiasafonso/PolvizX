package com.example.stancetrees.ui.screens.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.stancetrees.data.model.NodeDetailsResponse
import com.example.stancetrees.data.model.SubTopicDetails
import com.example.stancetrees.domain.tree.TreeGraphAnalyzer
import com.example.stancetrees.ui.components.SegmentedStanceBar
import com.example.stancetrees.ui.theme.AppColors
import com.example.stancetrees.ui.theme.CustomIcon
import com.example.stancetrees.ui.theme.IconType

//------------------------------------------------------------------#
//                          EntryDialogs                            #
//----Responsabilidad:----------------------------------------------#
//    - Mostrar el dialogo de detalle de rama (polarizacion y       #
//      sub-topicos) y la guia visual de interpretacion del arbol   #
//------------------------------------------------------------------#

@Composable
fun BranchDetailsDialog(
    branchId: Int,
    isLoading: Boolean,
    response: NodeDetailsResponse?,
    error: String?,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.85f),
            colors = CardDefaults.cardColors(containerColor = AppColors.DialogSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                BranchDialogHeader(branchId = branchId, rawName = response?.name, onDismiss = onDismiss)
                Spacer(modifier = Modifier.height(16.dp))
                when {
                    isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AppColors.AccentCyan)
                    }
                    error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(error, color = Color.Red, textAlign = TextAlign.Center)
                    }
                    response != null -> BranchDialogBody(response = response)
                }
            }
        }
    }
}

@Composable
private fun BranchDialogHeader(branchId: Int, rawName: String?, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rawName?.let(TreeGraphAnalyzer::cleanNodeName) ?: "Branch Details",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 2
            )
            Text("Branch ID: #$branchId", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        IconButton(onClick = onDismiss) { CustomIcon(IconType.Close, color = Color.White) }
    }
}

@Composable
private fun BranchDialogBody(response: NodeDetailsResponse) {
    val stanceText = response.stance ?: "Neutral / Mixed"
    val breakdown = TreeGraphAnalyzer.parseStanceBreakdown(stanceText)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionHeading("Polarization & Stance Distribution")
        Text(
            text = stanceText,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            fontWeight = FontWeight.Medium
        )
        if (breakdown.hasValues) {
            SegmentedStanceBar(
                proPct = breakdown.proPct,
                neuPct = breakdown.neuPct,
                antiPct = breakdown.antiPct,
                height = 16.dp,
                cornerRadius = 8.dp
            )
        }

        response.argument?.takeIf { it.isNotEmpty() }?.let { argText ->
            SectionHeading("Overview")
            Text(argText, style = MaterialTheme.typography.bodyMedium, color = Color.LightGray)
        }

        response.sub_topics?.takeIf { it.isNotEmpty() }?.let { subtopics ->
            SectionHeading("Proposals & Arguments by Sub-topic")
            subtopics.forEach { SubTopicCard(it) }
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = AppColors.AccentCyan,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun SubTopicCard(sub: SubTopicDetails) {
    val lowerStance = sub.stance.lowercase()
    val chipColor = when (lowerStance) {
        "favor" -> AppColors.StancePro
        "anti" -> AppColors.StanceAnti
        else -> AppColors.StanceNeutral
    }
    val borderColor = if (lowerStance in setOf("favor", "anti")) {
        chipColor.copy(alpha = 0.2f)
    } else {
        Color.White.copy(alpha = 0.1f)
    }

    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.03f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = TreeGraphAnalyzer.cleanNodeName(sub.name),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .background(chipColor.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(sub.stance.uppercase(), color = chipColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (sub.argument.isNotEmpty()) {
                Text(sub.argument, style = MaterialTheme.typography.bodyMedium, color = Color.LightGray)
            }

            val opinions = listOfNotNull(sub.op1, sub.op2, sub.op3).filter { it.isNotEmpty() && it != "nan" }
            if (opinions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    opinions.forEach { opinion ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("•", color = AppColors.AccentCyan)
                            Text(opinion, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HelpVisualGuideDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.85f),
            colors = CardDefaults.cardColors(containerColor = AppColors.DialogSurface),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                HelpDialogHeader(onDismiss = onDismiss)
                Spacer(modifier = Modifier.height(16.dp))
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    HelpGuideSection(
                        title = "Nodes and Connections (Structure)",
                        description = "The tree organizes the thematic debate. The central root represents " +
                            "the start of the discussion, and the outer branches are the specialized " +
                            "arguments that sprouted later.",
                        items = listOf(
                            "• Nodes (Points): Each point represents a subtopic or argument. " +
                                "Its size indicates the volume of tweets grouped in it.",
                            "• Connections (Lines): Indicate logical ancestry. Opinions flow from " +
                                "general ideas towards more specific arguments at the extremities."
                        )
                    )
                    HelpGuideSection(
                        title = "The Colors (Stance)",
                        description = "The color of each node indicates the dominant inclination or " +
                            "stance of the tweets contained in that subtopic:",
                        items = listOf(
                            "• Green (Pro): Opinions and arguments in favor of the debate topic.",
                            "• Yellow / Gray (Neutral): Neutral, informative, or split stance discussions.",
                            "• Red (Anti): Opinions and arguments against the debate topic."
                        )
                    )
                    HelpGuideSection(
                        title = "Time Evolution (Timeline)",
                        description = "By activating the timeline, you can play back how public opinion " +
                            "was born and grew in real time:",
                        items = listOf(
                            "• Organic Sprouting: New nodes slide and sprout from their parents, " +
                                "showing when an argument was introduced into the conversation.",
                            "• Opacity changes: Nodes and lines light up gradually upon birth, " +
                                "helping you focus attention on areas of high recent activity.",
                            "• Color transition: You will see the colors of the points transition, " +
                                "representing opinion changes or audience polarization over the weeks."
                        )
                    )
                    HelpGuideSection(
                        title = "Guidelines and Bounding Boxes (Main Branches)",
                        description = "The dotted boxes in the margins group entire opinion " +
                            "communities (main branches):",
                        items = listOf(
                            "• Bounding Boxes: Delimit the discussion territory of a particular " +
                                "branch. They expand dynamically and change color in sync with " +
                                "the average stance of active members.",
                            "• Guidelines: Connect each margin summary card with the current " +
                                "geographic center of its opinions on the tree."
                        )
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.AccentPurple,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Understood!", fontWeight = FontWeight.Bold, fontSize = 14.sp) }
            }
        }
    }
}

@Composable
private fun HelpDialogHeader(onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CustomIcon(IconType.Lightbulb, color = AppColors.AccentPurple, modifier = Modifier.size(28.dp))
            Text(
                text = "Visual Guide: How to read the tree?",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.background(Color.White.copy(alpha = 0.08f), CircleShape).size(36.dp)
        ) {
            CustomIcon(IconType.Close, color = Color.White)
        }
    }
}

@Composable
private fun HelpGuideSection(title: String, description: String, items: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.03f)),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = AppColors.AccentPurple, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(description, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, lineHeight = 16.sp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items.forEach { item ->
                    Text(
                        text = item,
                        color = Color.LightGray,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }
        }
    }
}
