package com.garickbox.jecwebgo.data.network

import android.content.Context
import com.garickbox.jecwebgo.util.TitleUtil
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Синглтон-кэш TmdbData в памяти + предрасчитанные O(1) индексы
 * (по нормализованному названию, жанрам, актёрам).
 */
object TmdbCache {
    private val mutex = Mutex()
    private val NORM_REGEX = Regex("[^а-яёa-z0-9]")

    private class TmdbIndex(
        val titleMap: Map<String, TmdbMovie>,
        val byGenre: Map<Int, List<TmdbMovie>>,
        val byActor: Map<Int, List<TmdbMovie>>
    )

    @Volatile private var data: TmdbData? = null
    @Volatile private var index: TmdbIndex? = null
    @Volatile private var firstLoadDone: Boolean = false

    private fun norm(s: String): String = s.lowercase().replace(NORM_REGEX, "")

    private fun buildIndex(tmdb: TmdbData): TmdbIndex {
        val titleMap = HashMap<String, TmdbMovie>(tmdb.movies.size * 2)
        val genreBuckets = HashMap<Int, ArrayList<TmdbMovie>>(32)
        val actorBuckets = HashMap<Int, ArrayList<TmdbMovie>>(1024)

        for (m in tmdb.movies) {
            val nTitle = norm(TitleUtil.cleanTitle(m.title))
            if (nTitle.isNotEmpty() && nTitle !in titleMap) titleMap[nTitle] = m
            val nOrig = norm(m.original_title)
            if (nOrig.isNotEmpty() && nOrig !in titleMap) titleMap[nOrig] = m

            for (gid in m.genre_ids) {
                genreBuckets.getOrPut(gid) { ArrayList() }.add(m)
            }
            val seenActors = HashSet<Int>(16)
            for (aid in m.cast_ids) {
                if (seenActors.add(aid)) actorBuckets.getOrPut(aid) { ArrayList() }.add(m)
            }
            for (c in m.cast_details) {
                if (c.id > 0 && seenActors.add(c.id)) actorBuckets.getOrPut(c.id) { ArrayList() }.add(m)
            }
        }

        val sortedGenres = genreBuckets.mapValues { (_, list) ->
            list.sortedByDescending { it.vote_count }.take(100)
        }
        val sortedActors = actorBuckets.mapValues { (_, list) ->
            list.sortedByDescending { it.rating }.take(100)
        }
        return TmdbIndex(titleMap, sortedGenres, sortedActors)
    }

    suspend fun load(
        ctx: Context,
        onProgress: (readBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): TmdbData? {
        data?.let { return it }
        return mutex.withLock {
            data?.let { return@withLock it }
            val loadedRaw = TmdbRepository.load(ctx, onProgress)
            val loaded = loadedRaw?.let { raw ->
                val dm = raw.movies.distinctBy { it.id }
                val da = raw.top_actors.distinctBy { it.id }
                if (dm.size != raw.movies.size || da.size != raw.top_actors.size) {
                    android.util.Log.w("JecWeb", "TmdbCache sanitize: movies ${raw.movies.size}->${dm.size}, actors ${raw.top_actors.size}->${da.size}")
                }
                raw.copy(movies = dm, top_actors = da)
            }
            if (loaded != null) {
                index = buildIndex(loaded)
                data = loaded
                android.util.Log.d("JecWeb", "TmdbCache: cached+indexed ${loaded.movies.size} movies, ${loaded.top_actors.size} actors")
            }
            firstLoadDone = true
            loaded
        }
    }

    fun peek(): TmdbData? = data
    fun isReady(): Boolean = data != null
    fun invalidate() { data = null; index = null; firstLoadDone = false }

    /** O(1) поиск по названию без скана 10k фильмов и перекомпиляции Regex. */
    fun findByTitle(rawTitle: String): TmdbMovie? {
        val idx = index ?: return null
        if (rawTitle.isBlank()) return null
        val cleanT = TitleUtil.cleanTitle(rawTitle).trim()
        if (cleanT.length < 2) return null
        val normT = norm(cleanT)
        if (normT.isNotEmpty()) {
            idx.titleMap[normT]?.let { return it }
        }
        if (cleanT.contains(":")) {
            val sub = norm(cleanT.substringBefore(":"))
            if (sub.isNotEmpty()) idx.titleMap[sub]?.let { return it }
        }
        if (cleanT.contains(" - ")) {
            val sub = norm(cleanT.substringBefore(" - "))
            if (sub.isNotEmpty()) idx.titleMap[sub]?.let { return it }
        }
        return null
    }

    suspend fun byGenre(ctx: Context, genreId: Int): List<TmdbMovie> {
        if (data == null) load(ctx)
        return index?.byGenre?.get(genreId) ?: data?.byGenre(genreId) ?: emptyList()
    }

    suspend fun byActorId(ctx: Context, personId: Int): List<TmdbMovie> {
        if (data == null) load(ctx)
        return index?.byActor?.get(personId) ?: data?.byActorId(personId) ?: emptyList()
    }

    suspend fun peekOrLoad(ctx: Context): TmdbData? {
        data?.let { return it }
        return load(ctx)
    }
}
