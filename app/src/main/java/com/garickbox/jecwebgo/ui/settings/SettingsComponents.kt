package com.garickbox.jecwebgo.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.garickbox.jecwebgo.data.store.SettingsStore
import com.garickbox.jecwebgo.domain.model.Settings
import com.garickbox.jecwebgo.ui.common.TvSupport
import com.garickbox.jecwebgo.ui.common.tvFocusable
import com.garickbox.jecwebgo.ui.common.win95.Win95Button
import com.garickbox.jecwebgo.ui.common.win95.Win95Checkbox
import com.garickbox.jecwebgo.ui.common.win95.Win95Radio
import com.garickbox.jecwebgo.ui.common.win95.Win95TextField
import com.garickbox.jecwebgo.ui.common.win95.Win95TitleBar
import com.garickbox.jecwebgo.ui.common.win95.win95Bevel
import com.garickbox.jecwebgo.ui.theme.Win95Colors
import com.garickbox.jecwebgo.util.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay

@Composable
internal fun SettingSection(
    title: String,
    trailing: String = "",
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Win95Colors.Face)
            .win95Bevel(raised = true, thickness = 2.dp)
            .padding(6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = Win95Colors.Text
            )
            if (trailing.isNotBlank()) {
                Spacer(Modifier.weight(1f))
                Text(
                    trailing,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Win95Colors.TextDim
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Win95Colors.Gray)
        )
        Spacer(Modifier.height(6.dp))
        content()
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
internal fun ToggleSettingRow(
    checked: Boolean,
    label: String,
    onToggle: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvFocusable(
                focusedBorderColor = Win95Colors.Navy,
                cornerRadius = 0.dp,
                borderWidth = 2.dp,
                liteMode = true
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Win95Checkbox(checked = checked, onToggle = onToggle, focusable = false)
        Spacer(Modifier.width(6.dp))
        SettingLabel(label)
    }
}

@Composable
internal fun SettingRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
internal fun SettingLabel(text: String) {
    Text(
        text,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
        color = Win95Colors.Text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
internal fun SettingsStatusSeg(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(Win95Colors.Face)
            .win95Bevel(raised = false, thickness = 1.dp)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            color = Win95Colors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
