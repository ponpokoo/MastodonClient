package io.github.ponpokoo.mastodonclient.feature.status

import io.github.ponpokoo.mastodonclient.domain.model.RequestException
import io.github.ponpokoo.mastodonclient.domain.model.RequestFailure
import io.github.ponpokoo.mastodonclient.domain.model.StatusTranslation
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.domain.session.BrowsingSession
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStreamEvent
import io.github.ponpokoo.mastodonclient.feature.common.SessionScopedViewModel
import java.util.IllformedLocaleException
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal fun translationLocale(tag: String?): Locale? = try {
    tag?.trim()?.let { Locale.Builder().setLanguageTag(it).build() }
        ?.takeUnless { it.language.isEmpty() || it.language == "mul" || it.language == "zxx" }
} catch (_: IllformedLocaleException) {
    null
}

internal data class TranslationTarget(val tag: String, val followsDevice: Boolean) {
    fun requestLanguageFor(status: TimelineStatus, pairs: Map<String, List<String>>?): String? {
        if (status.visibility !in setOf("public", "unlisted") || status.contentHtml.isBlank()) return null
        val destination = translationLocale(tag) ?: return null
        val source = translationLocale(status.language)
        if (source?.language == destination.language) return null
        val preferred = destination.toLanguageTag()
        val base = destination.language
        if (pairs == null) return source?.let { if (followsDevice) base else preferred }
        val sourceTag = source?.toLanguageTag() ?: "und"
        val available = pairs.entries.firstOrNull { it.key.equals(sourceTag, ignoreCase = true) }?.value.orEmpty()
        return available.firstOrNull { it.equals(preferred, ignoreCase = true) }
            ?: available.firstOrNull { followsDevice && it.equals(base, ignoreCase = true) }
    }
}

internal data class TranslationKey(
    val statusId: String,
    val contentHtml: String,
    val sourceLanguage: String?,
    val spoilerText: String,
    val target: TranslationTarget,
) {
    constructor(status: TimelineStatus, target: TranslationTarget) :
        this(status.statusId, status.contentHtml, status.language, status.spoilerText, target)
}

internal data class TranslationEntry(
    val key: TranslationKey,
    val requestedLanguage: String,
    val result: StatusTranslation? = null,
    val showingTranslation: Boolean = true,
)

internal data class StatusTranslationState(
    val snapshot: BrowsingSession.Snapshot? = null,
    val entries: Map<String, TranslationEntry> = emptyMap(),
)

internal class StatusTranslationViewModel(
    private val repository: TimelineRepository,
    browsing: BrowsingSession,
) : SessionScopedViewModel(browsing) {
    private val mutableState = MutableStateFlow(StatusTranslationState())
    val state = mutableState.asStateFlow()
    private val mutableErrors = MutableSharedFlow<Pair<BrowsingSession.Snapshot, RequestFailure?>>(extraBufferCapacity = 1)
    val errors = mutableErrors.asSharedFlow()
    private val requests = mutableMapOf<String, Job>()
    private var target: TranslationTarget? = null

    init { observeSession() }

    override fun onSessionChanged(snapshot: BrowsingSession.Snapshot) {
        requests.clear()
        mutableState.value = StatusTranslationState(snapshot)
    }

    fun setTarget(next: TranslationTarget?) {
        if (target == next) return
        target = next
        requests.values.forEach(Job::cancel)
        requests.clear()
        mutableState.value = mutableState.value.copy(entries = emptyMap())
    }

    fun translate(snapshot: BrowsingSession.Snapshot, status: TimelineStatus, target: TranslationTarget,
        pairs: Map<String, List<String>>?) {
        if (snapshot != currentSnapshot()) return
        val language = target.requestLanguageFor(status, pairs) ?: return
        setTarget(target)
        val id = status.statusId
        val key = TranslationKey(status, target)
        val previous = mutableState.value.entries[id]?.takeIf { it.key == key && it.requestedLanguage == language }
        if (previous != null) {
            if (previous.result != null) rememberEntry(previous.copy(showingTranslation = true))
            return
        }
        remove(id)
        val pending = TranslationEntry(key, language)
        rememberEntry(pending)
        requests[id] = requestScope.launch(start = CoroutineStart.LAZY) {
            val response = repository.translateStatus(requireNotNull(snapshot.account), id, language).forSession(snapshot)
            if (mutableState.value.entries[id] != pending) return@launch
            requests.remove(id)
            response.onSuccess { rememberEntry(pending.copy(result = it)) }.onFailure {
                remove(id)
                mutableErrors.tryEmit(snapshot to (it as? RequestException)?.failure)
            }
        }
        requests.getValue(id).start()
    }

    fun showOriginal(snapshot: BrowsingSession.Snapshot, key: TranslationKey) {
        if (snapshot != currentSnapshot()) return
        val entry = mutableState.value.entries[key.statusId]?.takeIf { it.key == key && it.result != null } ?: return
        rememberEntry(entry.copy(showingTranslation = false))
    }

    override fun onChange(change: BrowsingSession.Change) {
        when (change) {
            is BrowsingSession.Change.StatusDeleted -> remove(change.statusId)
            is BrowsingSession.Change.Stream -> when (val event = change.event) {
                is TimelineStreamEvent.StatusAdded -> if (event.isEdit) remove(event.status.statusId)
                is TimelineStreamEvent.StatusDeleted -> remove(event.statusId)
                else -> Unit
            }
            is BrowsingSession.Change.StatusUpdated -> if (change.field == null) removeIfChanged(change.status)
            else -> Unit
        }
    }

    private fun removeIfChanged(status: TimelineStatus) {
        val entry = mutableState.value.entries[status.statusId] ?: return
        if (entry.key != TranslationKey(status, entry.key.target)) remove(status.statusId)
    }

    private fun remove(id: String) {
        requests.remove(id)?.cancel()
        mutableState.value = mutableState.value.copy(entries = mutableState.value.entries - id)
    }

    private fun rememberEntry(entry: TranslationEntry) {
        val id = entry.key.statusId
        val entries = (mutableState.value.entries - id) + (id to entry)
        val oldestCompleted = entries.entries.firstOrNull { it.value.result != null }?.key
        mutableState.value = mutableState.value.copy(entries =
            if (entries.size > 64 && oldestCompleted != null) entries - oldestCompleted else entries)
    }
}
