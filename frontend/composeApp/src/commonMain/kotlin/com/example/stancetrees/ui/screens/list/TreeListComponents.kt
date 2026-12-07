package com.example.stancetrees.ui.screens.list

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.stancetrees.state.StanceTreeListController
import com.example.stancetrees.state.StanceTreeListState
import com.example.stancetrees.ui.components.CurvedBottomBarShape
import com.example.stancetrees.ui.theme.AppColors
import com.example.stancetrees.ui.theme.CustomIcons

//------------------------------------------------------------------#
//                       TreeListComponents                         #
//----Responsabilidad:----------------------------------------------#
//    - Proveer los subcomponentes visuales del catalogo de arboles #
//      (tarjeta de archivo, barra inferior curvada y renombrado)   #
//------------------------------------------------------------------#

@Composable
fun RenameTreeDialog(state: StanceTreeListState, controller: StanceTreeListController) {
    if (!state.showRenameDialog) return
    AlertDialog(
        onDismissRequest = { state.showRenameDialog = false },
        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        containerColor = AppColors.CardSurface.copy(alpha = 0.85f),
        title = { Text("Rename tree", color = AppColors.TextPrimary) },
        text = {
            Column {
                Text("Type the new name", color = AppColors.TextSecondary)
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = state.newNameInput,
                    onValueChange = { state.newNameInput = it },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.White.copy(0.04f),
                        unfocusedContainerColor = Color.White.copy(0.02f),
                        focusedTextColor = AppColors.TextPrimary,
                        unfocusedTextColor = AppColors.TextPrimary,
                        focusedIndicatorColor = AppColors.AccentPurple,
                        unfocusedIndicatorColor = Color.White.copy(alpha = 0.1f)
                    ),
                    shape = RoundedCornerShape(8.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { controller.renameTree() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.AccentPurple,
                    contentColor = Color.Black
                )
            ) { Text("Save", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = { state.showRenameDialog = false }) {
                Text("Cancel", color = AppColors.TextSecondary)
            }
        }
    )
}

@Composable
fun StanceTreeBottomBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onCreateClick: () -> Unit
) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(80.dp),
            color = AppColors.CardSurface.copy(alpha = 0.6f),
            shape = CurvedBottomBarShape(circleRadius = 38.dp, cornerRadius = 10.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            shadowElevation = 10.dp
        ) {
            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { onTabSelected(0) },
                    icon = { Icon(CustomIcons.Person, null) },
                    label = { Text("Private") },
                    colors = bottomBarItemColors(AppColors.AccentPurple),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(80.dp))
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { onTabSelected(1) },
                    icon = { Icon(CustomIcons.Public, null) },
                    label = { Text("Community") },
                    colors = bottomBarItemColors(AppColors.AccentTeal),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        FloatingActionButton(
            onClick = onCreateClick,
            shape = CircleShape,
            containerColor = AppColors.AccentPurple,
            contentColor = Color.Black,
            elevation = FloatingActionButtonDefaults.elevation(8.dp),
            modifier = Modifier.offset(y = (-46).dp).size(64.dp)
        ) {
            Icon(CustomIcons.Add, contentDescription = "Create", modifier = Modifier.size(32.dp), tint = Color.Black)
        }
    }
}

@Composable
private fun bottomBarItemColors(selectedColor: Color) = NavigationBarItemDefaults.colors(
    selectedIconColor = selectedColor,
    selectedTextColor = selectedColor,
    indicatorColor = Color.Transparent,
    unselectedIconColor = AppColors.TextSecondary,
    unselectedTextColor = AppColors.TextSecondary
)

@Composable
fun TreeItemCard(
    fileName: String,
    isPublicTab: Boolean,
    isPublished: Boolean,
    onDownload: () -> Unit,
    onVisualize: () -> Unit,
    onTogglePublish: () -> Unit,
    onRename: () -> Unit
) {
    val displayName = if (fileName.length > 20) fileName.take(15) + "..." else fileName
    val accentColor = if (isPublicTab) AppColors.AccentTeal else AppColors.AccentPurple

    Card(
        colors = CardDefaults.cardColors(containerColor = AppColors.CardSurface.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).background(accentColor.copy(0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(CustomIcons.Folder, null, tint = accentColor)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = AppColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isPublicTab) "Public" else "Private",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextSecondary
                )
            }
            if (!isPublicTab) {
                IconButton(onClick = onRename) { Icon(CustomIcons.Edit, "Rename", tint = AppColors.TextSecondary) }
                IconButton(onClick = onTogglePublish) {
                    Icon(
                        CustomIcons.Public,
                        contentDescription = "Publish",
                        tint = if (isPublished) AppColors.AccentTeal else AppColors.TextSecondary.copy(alpha = 0.5f)
                    )
                }
            }
            IconButton(onClick = onVisualize) { Icon(CustomIcons.PlayArrow, "Visualize", tint = AppColors.AccentTeal) }
            IconButton(onClick = onDownload) { Icon(CustomIcons.Download, "Download", tint = AppColors.TextSecondary) }
        }
    }
}
