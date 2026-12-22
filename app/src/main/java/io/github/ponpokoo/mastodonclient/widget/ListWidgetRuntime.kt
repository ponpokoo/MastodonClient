package io.github.ponpokoo.mastodonclient.widget

import android.content.Context
import androidx.startup.Initializer
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.ponpokoo.mastodonclient.core.network.ApiClientFactory
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.core.security.SecureAuthStore
import io.github.ponpokoo.mastodonclient.data.repository.DefaultAuthRepository
import io.github.ponpokoo.mastodonclient.data.repository.DefaultTimelineRepository
import io.github.ponpokoo.mastodonclient.domain.model.SavedTimelineKind
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.feature.common.moderationPlainText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.util.concurrent.TimeUnit

internal object ListWidgetRuntime {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clients = ApiClientFactory()
    val timelines = DefaultTimelineRepository(clients)

    fun auth(context: Context) = DefaultAuthRepository(clients, SecureAuthStore(context.applicationContext))
}

/** The launcher keeps its last view, so push an empty view when the backing account disappears. */
class ListWidgetInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        val auth = ListWidgetRuntime.auth(context)
        ListWidgetRuntime.scope.launch {
            auth.observeSessions().collect { sessions ->
                val ids = sessions.mapTo(mutableSetOf()) { it.sessionId }
                for (id in ListWidgetProvider.widgetIds(context)) {
                    val state = ListWidgetStorage.read(context, id) ?: continue
                    val source = state.source ?: continue
                    if (source.sessionId in ids) {
                        ListWidgetRefreshWorker.schedulePeriodic(context, id, replace = false)
                        continue
                    }
                    if (ListWidgetStorage.removeIfCurrent(context, id, state.generation)) {
                        ListWidgetRefreshWorker.cancel(context, id)
                        ListWidgetProvider.render(context, id)
                    }
                }
            }
        }
        ListWidgetRuntime.scope.launch {
            combine(auth.observeActiveSession(), UserPreferencesStore(context).drafts) { _, _ -> Unit }
                .collect { ComposerWidgetProvider.renderPlaced(context) }
        }
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}

class ListWidgetRefreshWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val id = inputData.getInt(KEY_ID, -1)
        val context = applicationContext
        val snapshot = ListWidgetStorage.read(context, id) ?: return@withContext Result.success()
        val source = snapshot.source ?: return@withContext Result.success()
        val auth = ListWidgetRuntime.auth(context)
        val session = auth.getSessions().firstOrNull { it.sessionId == source.sessionId }
        if (session == null) {
            if (ListWidgetStorage.removeIfCurrent(context, id, snapshot.generation)) {
                cancel(context, id)
                ListWidgetProvider.render(context, id)
            }
            return@withContext Result.success()
        }
        val page = ListWidgetRuntime.timelines.getSavedTimeline(session, SavedTimelineKind.List, source.listId)
        val words = UserPreferencesStore(context).preferences.first().wordMutes[session.sessionId].orEmpty()
        val current = auth.getSessions().firstOrNull { it.sessionId == source.sessionId }
        if (!session.hasSameCredentials(current)) return@withContext Result.success()
        val previews = page.getOrNull()?.let { widgetPreviews(it.statuses, words, ::moderationPlainText) }
        ListWidgetStorage.change(context, id) { latest ->
            if (latest.generation != snapshot.generation) latest
            else if (previews != null) latest.refreshed(previews)
            else {
                val code = (page.exceptionOrNull() as? HttpException)?.code()
                val base = if (code in setOf(401, 403, 404)) latest.refreshed(emptyList()) else latest
                base.copy(loadState = ListWidgetLoadState.Failed)
            }
        }
        if (previews != null) {
            prefetchWidgetAvatars(context, previews.map(ListWidgetPost::avatarUrl))
        }
        ListWidgetProvider.render(context, id)
        Result.success()
    }

    companion object {
        private const val KEY_ID = "list_widget_id"
        private const val PERIODIC_INTERVAL_HOURS = 1L
        private fun name(id: Int) = "list-widget-$id"
        private fun periodicName(id: Int) = "list-widget-periodic-$id"

        internal fun enqueue(context: Context, id: Int) {
            val work = OneTimeWorkRequestBuilder<ListWidgetRefreshWorker>()
                .setInputData(workDataOf(KEY_ID to id)).build()
            WorkManager.getInstance(context).enqueueUniqueWork(name(id), ExistingWorkPolicy.REPLACE, work)
        }

        internal fun schedulePeriodic(context: Context, id: Int, replace: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val work = PeriodicWorkRequestBuilder<ListWidgetRefreshWorker>(PERIODIC_INTERVAL_HOURS, TimeUnit.HOURS)
                .setInitialDelay(PERIODIC_INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setInputData(workDataOf(KEY_ID to id))
                .build()
            val policy = if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(periodicName(id), policy, work)
        }

        internal fun cancel(context: Context, id: Int) {
            val manager = WorkManager.getInstance(context)
            manager.cancelUniqueWork(name(id))
            manager.cancelUniqueWork(periodicName(id))
        }
    }
}
