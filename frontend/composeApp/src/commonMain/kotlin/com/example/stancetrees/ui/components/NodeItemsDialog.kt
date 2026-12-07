package com.example.stancetrees.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.stancetrees.data.model.NodeItem
import com.example.stancetrees.data.model.NodeItemsResponse
import com.example.stancetrees.data.model.OEmbedResponse
import com.example.stancetrees.data.model.OEmbedResult
import com.example.stancetrees.data.repository.TweetOEmbedService
import com.example.stancetrees.ui.theme.AppColors
import com.example.stancetrees.ui.theme.CustomIcon
import com.example.stancetrees.ui.theme.IconType

//------------------------------------------------------------------#
//                        NodeItemsDialog                           #
//----Responsabilidad:----------------------------------------------#
//    - Mostrar el listado filtrable de opiniones y tweets de un    #
//      nodo, hidratando tweets activos mediante TweetOEmbedService #
//------------------------------------------------------------------#

@Composable
fun NodeItemsDialog(
    nodeId: Int,
    isLoading: Boolean,
    response: NodeItemsResponse?,
    error: String?,
    oEmbedCache: MutableMap<String, OEmbedResult>,
    oEmbedService: TweetOEmbedService,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.85f),
            colors = CardDefaults.cardColors(containerColor = AppColors.BackgroundStart),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                ItemsDialogHeader(nodeId = nodeId, onDismiss = onDismiss)
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                Spacer(modifier = Modifier.height(12.dp))

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    ItemsDialogBody(
                        isLoading = isLoading,
                        response = response,
                        error = error,
                        oEmbedCache = oEmbedCache,
                        oEmbedService = oEmbedService
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.AccentPurple,
                        contentColor = Color.Black
                    )
                ) { Text("Done") }
            }
        }
    }
}

@Composable
private fun ItemsDialogHeader(nodeId: Int, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "Node Elements",
                style = MaterialTheme.typography.titleLarge,
                color = AppColors.TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text("Node ID: #$nodeId", style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
        }
        IconButton(onClick = onDismiss) { CustomIcon(IconType.Close, color = AppColors.TextPrimary) }
    }
}

@Composable
private fun ItemsDialogBody(
    isLoading: Boolean,
    response: NodeItemsResponse?,
    error: String?,
    oEmbedCache: MutableMap<String, OEmbedResult>,
    oEmbedService: TweetOEmbedService
) {
    when {
        isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = AppColors.AccentPurple)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Loading elements...", color = AppColors.TextSecondary)
            }
        }
        error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(error, color = AppColors.StanceAnti, textAlign = TextAlign.Center)
        }
        response == null || response.items.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No elements found for this node.", color = AppColors.TextSecondary)
            }
        }
        else -> FilterableItemsList(response = response, oEmbedCache = oEmbedCache, oEmbedService = oEmbedService)
    }
}

@Composable
private fun FilterableItemsList(
    response: NodeItemsResponse,
    oEmbedCache: MutableMap<String, OEmbedResult>,
    oEmbedService: TweetOEmbedService
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredItems = remember(response.items, searchQuery) {
        if (searchQuery.isBlank()) response.items
        else response.items.filter { it.text.contains(searchQuery, ignoreCase = true) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Filter elements...", color = AppColors.TextSecondary) },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = AppColors.CardSurface,
                unfocusedContainerColor = AppColors.CardSurface,
                focusedTextColor = AppColors.TextPrimary,
                unfocusedTextColor = AppColors.TextPrimary,
                focusedIndicatorColor = AppColors.AccentPurple,
                unfocusedIndicatorColor = Color.Transparent
            ),
            shape = RoundedCornerShape(8.dp),
            singleLine = true
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Showing ${filteredItems.size} of ${response.items.size} elements",
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(filteredItems) { item ->
                NodeItemRow(
                    isTwitter = response.is_twitter,
                    item = item,
                    oEmbedCache = oEmbedCache,
                    oEmbedService = oEmbedService
                )
            }
        }
    }
}

@Composable
private fun NodeItemRow(
    isTwitter: Boolean,
    item: NodeItem,
    oEmbedCache: MutableMap<String, OEmbedResult>,
    oEmbedService: TweetOEmbedService
) {
    val tweetId = item.tweet_id
    if (!isTwitter || tweetId == null) {
        StandardItemCard(text = item.text, stance = item.stance)
        return
    }

    if (!oEmbedCache.containsKey(tweetId)) {
        LaunchedEffect(tweetId) {
            oEmbedCache[tweetId] = try {
                oEmbedService.fetchOEmbed(tweetId)
            } catch (e: Exception) {
                OEmbedResult.TransientError(e.message ?: "Network error")
            }
        }
        TwitterLoadingCard(stance = item.stance)
        return
    }

    when (val cached = oEmbedCache[tweetId]) {
        is OEmbedResult.Success -> TwitterActiveCard(tweetId, cached.response, item.text, item.stance)
        is OEmbedResult.Deleted, null -> TwitterDeletedCard(stance = item.stance)
        is OEmbedResult.TransientError -> TwitterErrorCard(
            stance = item.stance,
            error = cached.message,
            onRetry = { oEmbedCache.remove(tweetId) }
        )
    }
}

@Composable
private fun TwitterLoadingCard(stance: Double?) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.CardSurface),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = AppColors.AccentPurple,
                    strokeWidth = 2.dp
                )
                Text("Loading Tweet...", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            }
            StanceIndicatorDot(stance)
        }
    }
}

@Composable
private fun TwitterDeletedCard(stance: Double?) {
    StatusBadgeCard(
        title = "Tweet unavailable",
        description = "This tweet has been deleted, is private, or is unavailable in the API.",
        accentColor = AppColors.StanceAnti,
        stance = stance
    )
}

@Composable
private fun TwitterErrorCard(stance: Double?, error: String, onRetry: () -> Unit) {
    StatusBadgeCard(
        title = "Loading error",
        description = "Could not verify availability: $error",
        accentColor = AppColors.AccentWarning,
        stance = stance
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onRetry,
            modifier = Modifier.align(Alignment.End),
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.AccentWarning, contentColor = Color.Black),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text("Retry", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

@Composable
private fun StatusBadgeCard(
    title: String,
    description: String,
    accentColor: Color,
    stance: Double?,
    extraContent: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.CardSurface),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(accentColor, CircleShape))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = title,
                        color = accentColor,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                StanceIndicatorDot(stance)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(description, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
            extraContent()
        }
    }
}

@Composable
private fun TwitterActiveCard(tweetId: String, oEmbed: OEmbedResponse, text: String, stance: Double?) {
    val uriHandler = LocalUriHandler.current
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF222222)),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TweetAuthorRow(oEmbed = oEmbed)
                StanceIndicatorDot(stance)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(text, color = AppColors.TextPrimary, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("X/Twitter", style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
                TextButton(
                    onClick = { uriHandler.openUri("https://x.com/i/status/$tweetId") },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = AppColors.AccentPurple)
                ) {
                    Text("View on X ↗", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun TweetAuthorRow(oEmbed: OEmbedResponse) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val initials = oEmbed.author_name?.take(1)?.uppercase() ?: "X"
        Box(
            modifier = Modifier.size(36.dp).background(AppColors.AccentPurple, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = Color.Black,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = oEmbed.author_name ?: "Twitter User",
                color = AppColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium
            )
            val handle = oEmbed.author_url?.substringAfterLast("/")?.let { "@$it" } ?: "@user"
            Text(handle, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun StandardItemCard(text: String, stance: Double?) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.CardSurface),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Element", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                StanceIndicatorDot(stance)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(text, color = AppColors.TextPrimary, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
        }
    }
}
