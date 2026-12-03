package com.garickbox.jecwebgo.ui.common.win95

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.garickbox.jecwebgo.ui.common.tvFocusable
import com.garickbox.jecwebgo.ui.theme.Win95Colors

@Composable
fun Win95TextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    enabled: Boolean = true
) {
    val focusManager = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .background(Win95Colors.White)
            .win95Bevel(raised = false, thickness = 1.dp)
            .tvFocusable(
                focusedBorderColor = Win95Colors.Navy,
                cornerRadius = 0.dp,
                borderWidth = 2.dp,
                liteMode = true,
                enabled = enabled
            )
            .onPreviewKeyEvent { ev ->
                if (singleLine && ev.type == KeyEventType.KeyDown) {
                    when (ev.key) {
                        Key.DirectionDown -> {
                            focusManager.moveFocus(FocusDirection.Down)
                            true
                        }
                        Key.DirectionUp -> {
                            focusManager.moveFocus(FocusDirection.Up)
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .padding(horizontal = 4.dp, vertical = 3.dp),
        textStyle = TextStyle(
            color = Win95Colors.Text,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        ),
        singleLine = singleLine,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType)
    )
}

@Composable
fun Win95Radio(
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    focusable: Boolean = true
) {
    Box(
        modifier
            .size(13.dp)
            .background(Win95Colors.White, CircleShape)
            .border(1.dp, Win95Colors.Gray, CircleShape)
            .then(
                if (focusable) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSelect
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(Modifier.size(6.dp).background(Win95Colors.Black, CircleShape))
        }
    }
}
