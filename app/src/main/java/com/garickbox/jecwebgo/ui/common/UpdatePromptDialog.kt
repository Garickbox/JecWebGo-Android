package com.garickbox.jecwebgo.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.garickbox.jecwebgo.util.AppUpdater
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Диалог автообновления с GitHub: «Обновить» (скачивание с прогрессом + установщик) / «Позже». */
@Composable
fun UpdatePromptDialog(
    info: AppUpdater.UpdateInfo,
    onLater: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun later() {
        job?.cancel()
        AppUpdater.dismiss(ctx, info.build)
        onLater()
    }

    AlertDialog(
        onDismissRequest = { if (progress == null) later() },
        title = { Text("Доступно обновление build-${info.build}") },
        text = {
            Column {
                val sizeMb = if (info.sizeBytes > 0)
                    " · %.0f МБ".format(info.sizeBytes / 1_048_576.0) else ""
                val notes = info.notes?.takeIf { it.isNotBlank() }?.let { "\n\n" + it.take(600) } ?: ""
                Text("Новая версия build-${info.build}$sizeMb$notes")
                val p = progress
                if (p != null) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = p.coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text("Скачивание… ${(p.coerceIn(0f, 1f) * 100).toInt()}%")
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text("Ошибка: $it", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            if (progress == null) {
                Button(
                    onClick = {
                        error = null
                        job = scope.launch {
                            try {
                                val f = AppUpdater.downloadApk(ctx, info) { progress = it }
                                AppUpdater.installApk(ctx, f)
                                onLater()
                            } catch (e: Exception) {
                                progress = null
                                error = e.message ?: "не удалось скачать"
                            }
                        }
                    }
                ) { Text("Обновить") }
            }
        },
        dismissButton = {
            if (progress == null) {
                TextButton(onClick = { later() }) { Text("Позже") }
            }
        }
    )
}
