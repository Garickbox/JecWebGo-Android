package com.garickbox.jecwebgo.data.network

import android.content.Context
import com.garickbox.jecwebgo.util.MagnetUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromStream
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object DoubleOrEmptySerializer : KSerializer<Double> {
    override val descriptor = PrimitiveSerialDescriptor("DoubleOrEmpty", PrimitiveKind.DOUBLE)
    override fun deserialize(decoder: Decoder): Double {
        val input = decoder as? JsonDecoder ?: return 0.0
        val el = input.decodeJsonElement()
        return if (el is JsonPrimitive) (el.content.toDoubleOrNull() ?: 0.0) else 0.0
    }
    override fun serialize(encoder: Encoder, value: Double) { encoder.encodeDouble(value) }
}

@Serializable
data class SequelRef(
    val kp_id: String = "",
    val title: String = "",
    val year: String = "",
    val relation: String = ""
)

@androidx.compose.runtime.Immutable
@Serializable
data class TorrentItem(
    val title: String = "",
    val size: String = "",
    val seeds: Int = 0,
    val leeches: Int = 0,
    val magnet: String = "",
    val poster: String = "",
    @Serializable(with = DoubleOrEmptySerializer::class) val rating: Double = 0.0,
    val genre: String = "",
    val year: String = "",
    val description: String = "",
    val imdb_id: String = "",
    val kp_id: String = "",
    val category: String = "",
    val director: String = "",
    val actors: String = "",
    val slogan: String = "",
    val duration: Int = 0,
    val age_rating: String = "",
    val countries: String = "",
    @Serializable(with = DoubleOrEmptySerializer::class) val rating_imdb: Double = 0.0,
    val backdrop: String = "",
    val trailer: String = "",
    val sequels: List<SequelRef> = emptyList(),
    val next_episode: String = "",
    val next_episode_date: String = ""
)

@Serializable
data class MetaInfo(
    val generated_at: String = "",
    val count: Int = 0,
    val size_bytes: Long = 0
)

object DataRepository {
    private const val URL = "https://raw.githubusercontent.com/Garickbox/JecWebGo-Android/data/torrents.json"
    private const val FNAME = "torrents.json"
    private const val MAX_AGE_MS = 24L * 60 * 60 * 1000  // 24 часа
    private const val PREFS = "jecweb_data_sync"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private val refreshInFlight = AtomicBoolean(false)

    private val client = HttpClient.client.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request()
            val resp = chain.proceed(req)
            if (req.url.toString().contains("/data/posters/")) {
                resp.newBuilder()
                    .header("Cache-Control", "public, max-age=2592000")
                    .build()
            } else resp
        }
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val cacheLock = Any()
    @Volatile private var memCache: List<TorrentItem>? = null
    @Volatile private var hashIndex: Map<String, TorrentItem>? = null

    private fun file(ctx: Context) = File(ctx.filesDir, FNAME)

    private fun updateMemoryCache(items: List<TorrentItem>) {
        val map = HashMap<String, TorrentItem>(items.size * 2)
        for (it in items) {
            val h = MagnetUtil.hashOf(it.magnet)
            if (h.isNotEmpty() && h !in map) map[h] = it
        }
        memCache = items
        hashIndex = map
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun loadCached(ctx: Context): List<TorrentItem> {
        memCache?.let { return it }
        synchronized(cacheLock) {
            memCache?.let { return it }
            return try {
                val f = file(ctx)
                if (!f.exists()) emptyList()
                else {
                    val parsed = BufferedInputStream(FileInputStream(f), 65536).use {
                        json.decodeFromStream<List<TorrentItem>>(it)
                    }
                    updateMemoryCache(parsed)
                    parsed
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    fun findByHash(ctx: Context, hash: String): TorrentItem? {
        if (hash.isBlank()) return null
        if (hashIndex == null) loadCached(ctx)
        return hashIndex?.get(hash.lowercase())
    }

    fun cacheAge(ctx: Context): Long {
        val f = file(ctx)
        return if (f.exists()) System.currentTimeMillis() - f.lastModified() else Long.MAX_VALUE
    }

    private fun markChecked(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
    }

    fun shouldAutoRefresh(ctx: Context): Boolean {
        val now = System.currentTimeMillis()
        val lastCheck = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_CHECK, 0L)
        if (now - lastCheck < MAX_AGE_MS) return false
        return cacheAge(ctx) > MAX_AGE_MS
    }

    suspend fun loadMeta(ctx: Context): MetaInfo? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("https://raw.githubusercontent.com/Garickbox/JecWebGo-Android/data/meta.json").build()
            val text = client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext null
                r.body?.string().orEmpty()
            }
            if (text.length < 10) null else json.decodeFromString<MetaInfo>(text)
        } catch (_: Exception) { null }
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun refresh(ctx: Context): List<TorrentItem> = withContext(Dispatchers.IO) {
        if (!refreshInFlight.compareAndSet(false, true)) return@withContext loadCached(ctx)
        markChecked(ctx)
        val target = file(ctx)
        val tmp = File(ctx.filesDir, "$FNAME.tmp")
        try {
            val req = Request.Builder().url(URL).build()
            val okDownload = client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext loadCached(ctx)
                val stream = r.body?.byteStream() ?: return@withContext loadCached(ctx)
                tmp.outputStream().buffered(65536).use { out ->
                    stream.copyTo(out, 65536)
                }
                tmp.length() >= 100L
            }
            if (!okDownload) {
                tmp.delete()
                return@withContext loadCached(ctx)
            }
            val items = BufferedInputStream(FileInputStream(tmp), 65536).use {
                json.decodeFromStream<List<TorrentItem>>(it)
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            synchronized(cacheLock) { updateMemoryCache(items) }
            items
        } catch (_: Exception) {
            runCatching { tmp.delete() }
            loadCached(ctx)
        } finally {
            refreshInFlight.set(false)
        }
    }

    suspend fun load(ctx: Context): List<TorrentItem> = withContext(Dispatchers.IO) {
        val cached = loadCached(ctx)
        if (cached.isNotEmpty()) cached else refresh(ctx)
    }
}
