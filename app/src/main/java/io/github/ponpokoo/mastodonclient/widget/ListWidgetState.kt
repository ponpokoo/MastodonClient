package io.github.ponpokoo.mastodonclient.widget

import android.content.Context
import android.util.AtomicFile
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileNotFoundException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

internal const val LIST_WIDGET_MAX_POSTS = 20

@Serializable
internal data class ListWidgetSource(val sessionId: String, val listId: String)

@Serializable
internal data class ListWidgetPost(
    val id: String,
    val author: String,
    val excerpt: String,
    val createdAt: String,
    val avatarUrl: String = "",
)

@Serializable
internal data class ListWidgetState(
    val title: String,
    val source: ListWidgetSource?,
    val generation: String = UUID.randomUUID().toString(),
    val posts: List<ListWidgetPost> = emptyList(),
    val loadState: ListWidgetLoadState = ListWidgetLoadState.Loading,
) {
    fun refreshed(latest: List<ListWidgetPost>): ListWidgetState = copy(
        posts = latest,
        loadState = ListWidgetLoadState.Loaded,
    )
}

@Serializable
internal enum class ListWidgetLoadState { Loading, Loaded, Failed }

internal fun widgetPreviews(
    statuses: List<TimelineStatus>,
    mutedWords: List<String>,
    plainText: (String) -> String,
): List<ListWidgetPost> = statuses.asSequence()
    // The launcher is visible outside the signed-in app. Keep protected and warned content out.
    .filter { it.visibility == "public" && !it.sensitive && it.spoilerText.isBlank() && it.filtered.isNullOrEmpty() }
    .distinctBy(TimelineStatus::statusId)
    .mapNotNull { status ->
        val excerpt = plainText(status.contentHtml).trim()
        if (excerpt.isEmpty() || mutedWords.any { it.isNotBlank() && excerpt.contains(it, ignoreCase = true) }) {
            return@mapNotNull null
        }
        ListWidgetPost(
            id = status.statusId,
            author = status.author.displayName.ifBlank { status.author.accountName }.take(80),
            excerpt = excerpt.take(320),
            createdAt = status.createdAt,
            avatarUrl = status.author.avatarUrl,
        )
    }
    .take(LIST_WIDGET_MAX_POSTS)
    .toList()

private val TIME_ONLY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val MONTH_DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d", Locale.ROOT)
private val YEAR_MONTH_DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/M/d", Locale.ROOT)

internal fun formatWidgetPostTime(
    createdAt: String,
    now: Instant = Instant.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val instant = runCatching { Instant.parse(createdAt) }.getOrNull() ?: return ""
    val postDateTime = instant.atZone(zoneId)
    val nowDateTime = now.atZone(zoneId)
    return when {
        postDateTime.toLocalDate() == nowDateTime.toLocalDate() -> postDateTime.format(TIME_ONLY_FORMAT)
        postDateTime.year == nowDateTime.year -> postDateTime.format(MONTH_DAY_FORMAT)
        else -> postDateTime.format(YEAR_MONTH_DAY_FORMAT)
    }
}

/** One atomic, non-backed-up snapshot per widget. All access runs off the main thread. */
internal object ListWidgetStorage {
    private val json = Json { ignoreUnknownKeys = true }

    private fun file(context: Context, id: Int): AtomicFile =
        AtomicFile(File(context.noBackupFilesDir, "list-widget-$id.json"))

    @Synchronized
    fun read(context: Context, id: Int): ListWidgetState? = try {
        json.decodeFromString(file(context, id).readFully().decodeToString())
    } catch (_: FileNotFoundException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    @Synchronized
    fun write(context: Context, id: Int, value: ListWidgetState) {
        val target = file(context, id)
        val stream = target.startWrite()
        try {
            stream.write(json.encodeToString(value).encodeToByteArray())
            target.finishWrite(stream)
        } catch (error: Exception) {
            target.failWrite(stream)
            throw error
        }
    }

    @Synchronized
    fun change(context: Context, id: Int, transform: (ListWidgetState) -> ListWidgetState) {
        val previous = read(context, id) ?: return
        val updated = transform(previous)
        if (updated != previous) write(context, id, updated)
    }

    @Synchronized
    fun remove(context: Context, id: Int) = file(context, id).delete()

    @Synchronized
    fun removeIfCurrent(context: Context, id: Int, generation: String): Boolean {
        if (read(context, id)?.generation != generation) return false
        remove(context, id)
        return true
    }
}
