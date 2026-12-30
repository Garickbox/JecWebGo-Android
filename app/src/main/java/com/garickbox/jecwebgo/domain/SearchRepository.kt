package com.garickbox.jecwebgo.domain
import com.garickbox.jecwebgo.data.network.HttpClient
import com.garickbox.jecwebgo.domain.model.SearchItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.Request
import java.io.IOException
import kotlin.math.absoluteValue
object SearchRepository {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val last = arrayOf(0L)
    private val MIN_INTERVAL = 3000L

    /**
     * Поиск через JacRed. Основной путь — Jackett-совместимый
     * /api/v2.0/indexers/all/results: его использует веб-интерфейс jac.red,
     * и на публичном инстансе он отвечает без ключа (проверено 13.12.2026).
     * Нативный /api/v1.0/torrents публичный инстанс закрыл ключом
     * администратора (conf: configured=false, apikey=true) — его пробуем
     * только если задан свой apikey. Ошибки бросаем IOException'ом,
     * а не глотаем в пустой список.
     */
    suspend fun jacred(query: String, type: String = "", apiKey: String = "", baseUrl: String = "https://jac.red"): List<SearchItem> = withContext(Dispatchers.IO) {
        val elapsed = System.currentTimeMillis() - last[0]
        if (elapsed < MIN_INTERVAL) delay(MIN_INTERVAL - elapsed)
        last[0] = System.currentTimeMillis()
        val q = java.net.URLEncoder.encode(query, "UTF-8")
        val base = baseUrl.trim().trimEnd('/')
        val keyParam = if (apiKey.isNotBlank()) "&apikey=" + java.net.URLEncoder.encode(apiKey.trim(), "UTF-8") else ""
        try {
            val body = getChecked("$base/api/v2.0/indexers/all/results?query=$q$keyParam") { code ->
                IOException("JacRed вернул HTTP $code. Укажите свой инстанс и apikey в Настройки → JacRed")
            }
            parseJackettV2(body)
        } catch (e: Exception) {
            if (apiKey.isBlank()) throw e
            // Свой инстанс с ключом: пробуем нативный v1 как запасной путь
            try {
                val typeParam = if (type.isNotBlank() && type != "-1") "&type=$type" else ""
                val body = getChecked("$base/api/v1.0/torrents?search=$q$typeParam$keyParam") { code ->
                    IOException("JacRed v1 вернул HTTP $code")
                }
                parseJacred(body)
            } catch (_: Exception) { throw e }
        }
    }

    /**
     * Безключевой фолбэк: публичный API The Pirate Bay (apibay.org).
     * Англоязычная выдача, но работает без ключей и своего сервера.
     */
    suspend fun apibay(query: String): List<SearchItem> = withContext(Dispatchers.IO) {
        val q = java.net.URLEncoder.encode(query, "UTF-8")
        val body = getChecked("https://apibay.org/q.php?q=$q") { code ->
            IOException("apibay.org вернул HTTP $code")
        }
        parseApibay(body)
    }

    /**
     * Общая проверка доступности JacRed через актуальный v2-эндпоинт.
     * Достижимость != авторизация: ответ 401 от живого инстанса без ключа — не «мёртв».
     */
    fun probeJacred(baseUrl: String = "https://jac.red", apiKey: String = ""): Boolean = runCatching {
        val base = baseUrl.trim().trimEnd('/').ifBlank { "https://jac.red" }
        val keyParam = if (apiKey.isNotBlank()) "&apikey=" + java.net.URLEncoder.encode(apiKey.trim(), "UTF-8") else ""
        val url = "$base/api/v2.0/indexers/all/results?query=jecwebprobe99$keyParam"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        HttpClient.probeClient.newCall(req).execute().use { it.code < 500 }
    }.getOrDefault(false)

    private fun getChecked(url: String, onError: (Int) -> IOException): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36")
            .header("Accept", "application/json")
            .header("Accept-Language", "ru-RU,ru;q=0.9")
            .build()
        return HttpClient.client.newCall(req).execute().use { resp ->
            if (resp.code !in 200..299) throw onError(resp.code)
            resp.body?.string().orEmpty()
        }
    }

    private fun JsonPrimitive.intTol(): Int =
        intOrNull ?: contentOrNull?.toIntOrNull() ?: 0

    private fun JsonPrimitive.longTol(): Long =
        longOrNull ?: contentOrNull?.toLongOrNull() ?: 0L

    private val RE_TOPIC = Regex("""[?&]t=(\d+)""")

    /**
     * Чистый парсер Jackett-ответа JacRed v2 ({Results:[...]}).
     * Поля: Title, MagnetUri, Seeders, Size, PublishDate, Details и
     * фирменный info{quality, videotype, sizeName, voices}.
     */
    internal fun parseJackettV2(body: String): List<SearchItem> {
        val root = try { json.parseToJsonElement(body).jsonObject } catch (e: Exception) {
            throw IOException("JacRed вернул неожиданный ответ")
        }
        val arr = (root["Results"] ?: root["results"])?.jsonArray
            ?: throw IOException("JacRed вернул неожиданный ответ")
        return arr.mapNotNull { el ->
            val o = el.jsonObject
            val magnet = (o["MagnetUri"] ?: o["MagnetURI"])?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            if (magnet.isBlank()) return@mapNotNull null
            val info = o["info"]?.let { runCatching { it.jsonObject }.getOrNull() }
            val details = o["Details"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val topicSid = RE_TOPIC.find(details)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val sid = if (topicSid > 0) topicSid else magnet.hashCode().absoluteValue.coerceAtLeast(1)
            val size = o["Size"]?.jsonPrimitive?.longTol() ?: 0L
            val published = o["PublishDate"]?.jsonPrimitive?.contentOrNull.orEmpty()
            SearchItem(
                title = o["Title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                relased = published.take(4).takeIf { it.all { c -> c.isDigit() } }.orEmpty(),
                quality = info?.get("quality")?.jsonPrimitive?.intTol() ?: 0,
                videotype = info?.get("videotype")?.jsonPrimitive?.contentOrNull.orEmpty(),
                size = size,
                sizeName = info?.get("sizeName")?.jsonPrimitive?.contentOrNull?.ifBlank { null }
                    ?: if (size > 0) formatSize(size) else "",
                sid = sid,
                pir = o["Seeders"]?.jsonPrimitive?.intTol() ?: 0,
                magnet = magnet
            )
        }.sortedByDescending { it.pir }
    }

    /** Чистый парсер ответа JacRed — толерантен к sid-строке и полю seeders (API v4). */
    internal fun parseJacred(body: String): List<SearchItem> {
        val arr = try { json.parseToJsonElement(body).jsonArray } catch (e: Exception) {
            throw IOException("JacRed вернул неожиданный ответ")
        }
        return arr.mapNotNull { el ->
            val o = el.jsonObject
            val magnet = o["magnet"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val sid = o["sid"]?.jsonPrimitive?.intTol() ?: 0
            if (sid <= 0) return@mapNotNull null
            SearchItem(
                title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                relased = (o["relased"]?.jsonPrimitive?.contentOrNull ?: o["year"]?.jsonPrimitive?.contentOrNull).orEmpty(),
                quality = o["quality"]?.jsonPrimitive?.intTol() ?: 0,
                videotype = o["videotype"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                size = o["size"]?.jsonPrimitive?.longTol() ?: 0L,
                sizeName = o["sizeName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                sid = sid,
                pir = o["pir"]?.jsonPrimitive?.intTol() ?: o["seeders"]?.jsonPrimitive?.intTol() ?: 0,
                magnet = magnet
            )
        }.sortedByDescending { it.pir }
    }

    /** Чистый парсер apibay.org: все поля строки, magnet собирается из info_hash. */
    internal fun parseApibay(body: String): List<SearchItem> {
        val arr = try { json.parseToJsonElement(body).jsonArray } catch (e: Exception) {
            throw IOException("apibay.org вернул неожиданный ответ")
        }
        return arr.mapNotNull { el ->
            val o = el.jsonObject
            val hash = o["info_hash"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: return@mapNotNull null
            if (hash.length != 40) return@mapNotNull null
            val size = o["size"]?.jsonPrimitive?.longTol() ?: 0L
            val title = o["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val baseMagnet = buildString {
                append("magnet:?xt=urn:btih:")
                append(hash)
                if (title.isNotBlank()) {
                    append("&dn=")
                    append(java.net.URLEncoder.encode(title, "UTF-8"))
                }
            }
            SearchItem(
                title = title,
                size = size,
                sizeName = if (size > 0) formatSize(size) else "",
                sid = o["id"]?.jsonPrimitive?.intTol() ?: 0,
                pir = o["seeders"]?.jsonPrimitive?.intTol() ?: 0,
                magnet = com.garickbox.jecwebgo.util.MagnetUtil.enrich(baseMagnet)
            )
        }.sortedByDescending { it.pir }
    }

    internal fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = listOf("KB", "MB", "GB", "TB")
        var v = bytes.toDouble() / 1024
        var i = 0
        while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
        return "%.1f %s".format(java.util.Locale.US, v, units[i])
    }
}
