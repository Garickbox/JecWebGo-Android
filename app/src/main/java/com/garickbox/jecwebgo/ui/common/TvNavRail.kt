package com.garickbox.jecwebgo.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class TvNavItem(
    val id: String,
    val label: String,
    val icon: ImageVector
)

private val TvRailBg = Color(0xFF07080D)
private val TvAccent = Color(0xFF00A0D0)

/**
 * Боковая панель навигации для 10-foot TV UI:
 * фиксированная ширина без тяжёлых blur-теней и скачков макета (ALPAC style).
 */
@Composable
fun TvNavRail(
    items: List<TvNavItem>,
    selectedId: String,
    liteMode: Boolean,
    onSelect: (TvNavItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(92.dp)
            .fillMaxHeight()
            .background(TvRailBg)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "JecWeb\nTV",
            color = TvAccent,
            fontSize = 13.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 6.dp)
        )

        items.forEach { item ->
            val selected = item.id == selectedId
            val bg = if (selected) TvAccent.copy(alpha = 0.20f) else Color(0xFF111420)
            val tint = if (selected) Color.White else Color(0xFFB4BCD0)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg)
                    .tvFocusable(
                        focusedBorderColor = TvAccent,
                        cornerRadius = 10.dp,
                        borderWidth = 3.dp,
                        liteMode = liteMode,
                        scaleOnFocus = 1.02f
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(item) }
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (selected) {
                    Box(
                        Modifier
                            .width(28.dp)
                            .height(3.dp)
                            .background(TvAccent, RoundedCornerShape(2.dp))
                    )
                    Spacer(Modifier.height(5.dp))
                }
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = if (selected) TvAccent else tint,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.label,
                    color = tint,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
