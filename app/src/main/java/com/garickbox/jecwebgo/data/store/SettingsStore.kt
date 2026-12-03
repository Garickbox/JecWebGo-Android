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

    private const val PREFS_NAME = "jecweb_migrations"
    private const val KEY_SUBS_OFF_V1 = "subs_default_off_v1"

    @Synchronized
    fun load(ctx: Context): Settings {
        val loaded = try {
            val f = file(ctx)
            if (!f.exists()) Settings()
            else {
                val txt = f.readText()
                if (txt.isBlank()) Settings() else json.decodeFromString<Settings>(txt)
            }
        } catch (_: Exception) { Settings() }

        return try {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_SUBS_OFF_V1, false)) {
                prefs.edit().putBoolean(KEY_SUBS_OFF_V1, true).apply()
                if (loaded.auto_russian_subs) {
                    val migrated = loaded.copy(auto_russian_subs = false)
                    save(ctx, migrated)
                    return migrated
                }
            }
            loaded
        } catch (_: Exception) {
            loaded
        }
    }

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
