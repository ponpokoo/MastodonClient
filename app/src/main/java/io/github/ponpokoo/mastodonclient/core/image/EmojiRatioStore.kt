package io.github.ponpokoo.mastodonclient.core.image

import android.annotation.SuppressLint
import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Lightweight LRU cache + cacheDir persistence for public custom-emoji aspect ratios (width / height).
 * Stored alongside Coil image caches and cleared by the settings image-cache clear action.
 */
internal class EmojiRatioStore(
    private val cacheFile: File,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val persistDelayMs: Long = DEFAULT_PERSIST_DELAY_MS,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + ioDispatcher),
) {
    private val lock = Any()
    private val fileMutex = Mutex()
    private val cache = object : LinkedHashMap<String, Float>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float>?): Boolean =
            size > maxEntries
    }
    @Volatile private var loaded = false
    private var cachedSnapshot: Map<String, Float> = emptyMap()
    private var snapshotDirty = false
    private var generation = 0L
    private var persistJob: Job? = null

    private val mutableVersion = MutableStateFlow(0L)
    val version: StateFlow<Long> = mutableVersion.asStateFlow()

    val isLoaded: Boolean get() = loaded

    fun snapshotAll(): Map<String, Float> = synchronized(lock) {
        if (snapshotDirty) {
            cachedSnapshot = cache.toMap()
            snapshotDirty = false
        }
        cachedSnapshot
    }

    fun get(url: String): Float? {
        if (url.isBlank()) return null
        return synchronized(lock) { cache[url] }
    }

    fun snapshot(urls: Iterable<String>): Map<String, Float> = synchronized(lock) {
        buildMap {
            urls.forEach { url ->
                if (url.isNotBlank()) cache[url]?.let { put(url, it) }
            }
        }
    }

    fun put(url: String, ratio: Float): Boolean = putAll(mapOf(url to ratio))

    fun putAll(ratios: Map<String, Float>): Boolean {
        var changed = false
        synchronized(lock) {
            ratios.forEach { (url, ratio) ->
                if (isValidEntry(url, ratio)) {
                    val previous = cache[url]
                    if (previous == null || kotlin.math.abs(previous - ratio) > RATIO_EPSILON) {
                        cache[url] = ratio
                        changed = true
                    }
                }
            }
            if (changed) {
                generation++
                snapshotDirty = true
            }
        }
        if (changed) {
            schedulePersist()
        }
        return changed
    }

    suspend fun ensureLoaded() {
        if (loaded) return
        val loadedFromDisk = withContext(ioDispatcher) {
            fileMutex.withLock { readFile() }
        }
        var updated = false
        synchronized(lock) {
            if (!loaded) {
                // Keep any ratios recorded in-memory while disk loading was in flight.
                // clear() sets loaded = true, so cleared caches are never repopulated here.
                val inMemory = cache.toMap()
                cache.clear()
                loadedFromDisk.forEach { (url, ratio) -> cache[url] = ratio }
                inMemory.forEach { (url, ratio) -> cache[url] = ratio }
                snapshotDirty = true
                loaded = true
                updated = loadedFromDisk.isNotEmpty()
            }
        }
        if (updated) {
            mutableVersion.value = mutableVersion.value + 1L
        }
    }

    suspend fun flush() {
        val currentJob = synchronized(lock) {
            persistJob?.also { persistJob = null }
        }
        currentJob?.cancel()
        val snapshot = synchronized(lock) { cache.toMap() }
        withContext(ioDispatcher) {
            fileMutex.withLock { writeFile(snapshot) }
        }
    }

    suspend fun clear() {
        val currentJob = synchronized(lock) {
            generation++
            cache.clear()
            cachedSnapshot = emptyMap()
            snapshotDirty = false
            loaded = true
            persistJob?.also { persistJob = null }
        }
        currentJob?.cancel()
        withContext(ioDispatcher) {
            fileMutex.withLock {
                if (cacheFile.exists()) cacheFile.delete()
                val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
                if (tmp.exists()) tmp.delete()
            }
        }
        mutableVersion.value = mutableVersion.value + 1L
    }

    private fun schedulePersist() {
        synchronized(lock) {
            persistJob?.cancel()
            val expectedGeneration = generation
            persistJob = scope.launch {
                if (persistDelayMs > 0L) delay(persistDelayMs)
                val latest = synchronized(lock) {
                    if (generation != expectedGeneration) return@launch
                    cache.toMap()
                }
                fileMutex.withLock { writeFile(latest) }
            }
        }
    }

    private fun readFile(): Map<String, Float> {
        if (!cacheFile.isFile) return emptyMap()
        return try {
            val result = LinkedHashMap<String, Float>()
            cacheFile.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    val tab = line.indexOf('\t')
                    if (tab <= 0 || tab >= line.lastIndex) return@forEach
                    val ratio = line.substring(0, tab).toFloatOrNull() ?: return@forEach
                    val url = line.substring(tab + 1)
                    if (isValidEntry(url, ratio)) {
                        result[url] = ratio
                    }
                }
            }
            result
        } catch (_: IOException) {
            emptyMap()
        }
    }

    private fun writeFile(snapshot: Map<String, Float>) {
        try {
            cacheFile.parentFile?.mkdirs()
            val tempFile = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
            tempFile.bufferedWriter(Charsets.UTF_8).use { writer ->
                snapshot.forEach { (url, ratio) ->
                    if (isValidEntry(url, ratio)) {
                        writer.append(ratio.toString()).append('\t').append(url).append('\n')
                    }
                }
            }
            if (!tempFile.renameTo(cacheFile)) {
                tempFile.copyTo(cacheFile, overwrite = true)
                tempFile.delete()
            }
        } catch (_: IOException) {
            // Cache write failures are non-fatal; in-memory ratios remain usable.
        }
    }

    private fun isValidEntry(url: String, ratio: Float): Boolean =
        url.isNotBlank() &&
            !url.contains('\t') &&
            !url.contains('\n') &&
            !url.contains('\r') &&
            ratio.isFinite() &&
            ratio > 0f

    companion object {
        private const val FILE_NAME = "emoji_picker_ratios_v1.tsv"
        private const val DEFAULT_MAX_ENTRIES = 4_000
        private const val DEFAULT_PERSIST_DELAY_MS = 1_200L
        private const val RATIO_EPSILON = 0.005f

        @SuppressLint("StaticFieldLeak")
        @Volatile private var instance: EmojiRatioStore? = null

        fun get(context: Context): EmojiRatioStore = instance ?: synchronized(this) {
            instance ?: EmojiRatioStore(
                cacheFile = File(context.applicationContext.cacheDir, FILE_NAME),
            ).also { instance = it }
        }
    }
}
