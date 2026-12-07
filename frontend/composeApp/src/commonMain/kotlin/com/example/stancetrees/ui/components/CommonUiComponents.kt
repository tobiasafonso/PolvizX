package com.example.stancetrees.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stancetrees.domain.tree.StanceColorMapper
import com.example.stancetrees.state.AppScreen
import com.example.stancetrees.ui.theme.AppColors

//------------------------------------------------------------------#
//                      CommonUiComponents                          #
//----Responsabilidad:----------------------------------------------#
//    - Proveer componentes visuales reutilizables de la capa Vista #
//      (barra superior, overlay, barras de postura y selectores)   #
//------------------------------------------------------------------#

@Composable
fun CustomTopBar(currentScreen: AppScreen, onBack: () -> Unit, onLogout: () -> Unit) {
    if (currentScreen == AppScreen.VISUALIZE) return
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            when (currentScreen) {
                AppScreen.LIST -> {
                    Text(
                        "My Stance Trees",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(onClick = onLogout) {
                        Text("Log out", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                }
                AppScreen.CREATE -> {
                    TextButton(onClick = onBack) {
                        Text("← Back", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "New stance tree",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(60.dp))
                }
                else -> Unit
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    }
}

@Composable
fun LoadingOverlay(text: String) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.8f)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(16.dp))
            Text(text, color = Color.White)
        }
    }
}

class CurvedBottomBarShape(
    private val circleRadius: Dp,
    private val cornerRadius: Dp
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        return Outline.Generic(path = Path().apply {
            val radius = with(density) { circleRadius.toPx() }
            val corner = with(density) { cornerRadius.toPx() }
            val centerX = size.width / 2f

            moveTo(0f, 0f)
            lineTo(centerX - radius - corner, 0f)
            cubicTo(centerX - radius, 0f, centerX - radius, radius, centerX, radius)
            cubicTo(centerX + radius, radius, centerX + radius, 0f, centerX + radius + corner, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        })
    }
}

// Punto indicador unico para tweets u opiniones segun escala del backend (2.0 Pro / 1.0 Neu / 0.0 Anti)
@Composable
fun StanceIndicatorDot(stance: Double?, size: Dp = 12.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .background(StanceColorMapper.colorForNumericStance(stance), CircleShape)
    )
}

@Composable
fun SegmentedStanceBar(
    proPct: Int,
    neuPct: Int,
    antiPct: Int,
    height: Dp = 8.dp,
    cornerRadius: Dp = 4.dp
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color.White.copy(alpha = 0.05f))
    ) {
        if (proPct > 0) Box(Modifier.fillMaxHeight().weight(proPct.toFloat()).background(AppColors.StancePro))
        if (neuPct > 0) Box(Modifier.fillMaxHeight().weight(neuPct.toFloat()).background(AppColors.StanceNeutral))
        if (antiPct > 0) Box(Modifier.fillMaxHeight().weight(antiPct.toFloat()).background(AppColors.StanceAnti))
    }
}

@Composable
fun SimpleDropdown(
    label: String,
    options: List<String>,
    selected: String,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = AppColors.AccentPurple,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AppColors.SurfaceContainer.copy(alpha = 0.3f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = selected.ifEmpty { "Select Column..." },
                    color = AppColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text(if (expanded) "▲" else "▼", color = AppColors.AccentPurple, fontSize = 12.sp)
            }
        }
        if (expanded) {
            DropdownOptionsList(
                options = options,
                onPick = { option ->
                    onSelected(option)
                    expanded = false
                }
            )
        }
    }
}

@Composable
private fun DropdownOptionsList(options: List<String>, onPick: (String) -> Unit) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.CardSurface.copy(alpha = 0.9f)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(max = 200.dp)
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            options.forEach { option ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(option) }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(option, color = AppColors.TextPrimary)
                }
            }
        }
    }
}

@Composable
fun MappingChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val activeColor = when (label) {
        "Pro" -> AppColors.StancePro
        "Anti" -> AppColors.StanceAnti
        else -> AppColors.TextPrimary
    }
    val bgColor = if (selected) activeColor.copy(alpha = 0.2f) else Color.Transparent
    val borderColor = if (selected) activeColor else AppColors.TextSecondary.copy(alpha = 0.3f)
    val textColor = if (selected) activeColor else AppColors.TextSecondary

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, color = textColor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}
