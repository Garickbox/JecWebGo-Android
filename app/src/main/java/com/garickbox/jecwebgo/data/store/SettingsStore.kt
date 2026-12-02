package com.garickbox.jecwebgo.data.store

import android.content.Context
import com.garickbox.jecwebgo.domain.model.Settings
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object SettingsStore {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private fun file(ctx: Context) = File(ctx.filesDir, "settings.json")
    private fun tmpFile(ctx: Context) = File(ctx.filesDir, "settings.json.tmp")

    @Synchronized
    fun load(ctx: Context): Settings = try {
        val f = file(ctx)
        if (!f.exists()) Settings()
        else {
            val txt = f.readText()
            if (txt.isBlank()) Settings() else json.decodeFromString<Settings>(txt)
        }
    } catch (_: Exception) { Settings() }

    @Synchronized
    fun save(ctx: Context, s: Settings) {
        val encoded = json.encodeToString(s)
        val tmp = tmpFile(ctx)
        tmp.writeText(encoded)
        if (!tmp.renameTo(file(ctx))) {
            file(ctx).writeText(encoded)
            tmp.delete()
        }
    }
}
