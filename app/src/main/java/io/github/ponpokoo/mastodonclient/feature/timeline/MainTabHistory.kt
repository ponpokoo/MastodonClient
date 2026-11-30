package io.github.ponpokoo.mastodonclient.feature.timeline

import androidx.compose.runtime.saveable.listSaver

internal data class MainTabHistory(
    val sessionId: String? = null,
    private val visits: List<MainDestination> = listOf(MainDestination.Home),
    private val openedFromNotification: Boolean = false,
) {
    val selected: MainDestination get() = visits.last()
    val canGoBack: Boolean get() = visits.size > 1

    fun forSession(sessionId: String): MainTabHistory =
        if (this.sessionId == sessionId) this else MainTabHistory(sessionId)

    fun select(tab: MainDestination): MainTabHistory = when {
        selected == tab -> this
        openedFromNotification && tab == MainDestination.Home -> MainTabHistory(sessionId)
        else -> copy(visits = visits + tab)
    }

    fun goBack(): MainTabHistory = when {
        !canGoBack -> this
        openedFromNotification && visits.size == 2 -> MainTabHistory(sessionId)
        else -> copy(visits = visits.dropLast(1))
    }

    companion object {
        private const val NOTIFICATION_ENTRY = "notification-entry"

        fun fromNotification(sessionId: String) = MainTabHistory(
            sessionId,
            listOf(MainDestination.Home, MainDestination.Notifications),
            openedFromNotification = true,
        )

        val Saver = listSaver<MainTabHistory, String>(
            save = {
                val flags = if (it.openedFromNotification) listOf(NOTIFICATION_ENTRY) else emptyList()
                listOf(it.sessionId.orEmpty()) + it.visits.map(MainDestination::name) + flags
            },
            restore = { saved ->
                val fromNotification = saved.lastOrNull() == NOTIFICATION_ENTRY
                val savedVisits = saved.drop(1).let { if (fromNotification) it.dropLast(1) else it }
                val visits = savedVisits.map { name ->
                    MainDestination.entries.firstOrNull { it.name == name } ?: return@listSaver null
                }
                if (visits.isEmpty()) return@listSaver null
                val sessionId = saved.first().ifEmpty { null }
                when {
                    visits.first() == MainDestination.Home -> MainTabHistory(sessionId, visits, fromNotification)
                    // Earlier saves could have Notifications as the only root.
                    visits.last() == MainDestination.Home -> MainTabHistory(sessionId)
                    else -> MainTabHistory(sessionId, listOf(MainDestination.Home) + visits, openedFromNotification = true)
                }
            },
        )
    }
}
