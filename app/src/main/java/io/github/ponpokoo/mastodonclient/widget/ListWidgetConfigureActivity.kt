package io.github.ponpokoo.mastodonclient.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.common.runCatchingCancellable
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.MastodonList
import io.github.ponpokoo.mastodonclient.domain.model.hasSameCredentials
import io.github.ponpokoo.mastodonclient.domain.repository.AuthRepository
import io.github.ponpokoo.mastodonclient.domain.repository.TimelineRepository
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarHeight
import io.github.ponpokoo.mastodonclient.feature.common.AppTopBarIconButton
import io.github.ponpokoo.mastodonclient.feature.common.ScreenViewModelFactory
import io.github.ponpokoo.mastodonclient.feature.common.appTopBarColors
import io.github.ponpokoo.mastodonclient.feature.common.rememberIsScrolled
import io.github.ponpokoo.mastodonclient.ui.theme.MainTopBarTitleStyle
import io.github.ponpokoo.mastodonclient.ui.theme.MastodonClientTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ListWidgetConfigureActivity : ComponentActivity() {
    private var widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private val model by viewModels<ListWidgetSetupModel> {
        ScreenViewModelFactory {
            ListWidgetSetupModel(
                auth = ListWidgetRuntime.auth(this),
                timelines = ListWidgetRuntime.timelines,
                loadCurrentSource = {
                    withContext(Dispatchers.IO) { ListWidgetStorage.read(applicationContext, widgetId)?.source }
                },
            )
        }
    }
    private var saving = false

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id !in ListWidgetProvider.widgetIds(this)) {
            finish()
            return
        }
        widgetId = id
        enableEdgeToEdge()
        setContent {
            val preferences by remember { UserPreferencesStore(applicationContext).preferences }
                .collectAsStateWithLifecycle(initialValue = AppPreferences())
            MastodonClientTheme(themeMode = preferences.themeMode) {
                val state by model.state.collectAsStateWithLifecycle()
                WidgetSetupScreen(
                    state = state,
                    onSelectAccount = model::select,
                    onSelectList = { account, list ->
                        save(id, ListWidgetState(list.title, ListWidgetSource(account.sessionId, list.id)))
                    },
                    onClose = ::finish,
                )
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun WidgetSetupScreen(
        state: ListWidgetSetupState,
        onSelectAccount: (AccountSession) -> Unit,
        onSelectList: (AccountSession, MastodonList) -> Unit,
        onClose: () -> Unit,
    ) {
        val listState = rememberLazyListState()
        val scrolled = rememberIsScrolled(listState)
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            stringResource(R.string.widget_name),
                            style = MainTopBarTitleStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        AppTopBarIconButton(onClick = onClose) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    },
                    expandedHeight = AppTopBarHeight,
                    colors = appTopBarColors(scrolled = scrolled),
                )
            },
        ) { padding ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding()),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        stringResource(R.string.widget_setup_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (state.accounts.isEmpty() && !state.loading) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(R.string.widget_sign_in),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    val multipleAccounts = state.accounts.size > 1
                    items(state.accounts, key = { it.sessionId }) { account ->
                        val expanded = state.selectedAccount?.sessionId == account.sessionId
                        AccountListsCard(
                            account = account,
                            expanded = expanded,
                            collapsible = multipleAccounts,
                            loading = expanded && state.loading,
                            failed = expanded && state.failed,
                            lists = if (expanded) state.lists else emptyList(),
                            currentSource = state.currentSource,
                            onSelectAccount = { onSelectAccount(account) },
                            onSelectList = { list -> onSelectList(account, list) },
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun AccountListsCard(
        account: AccountSession,
        expanded: Boolean,
        collapsible: Boolean,
        loading: Boolean,
        failed: Boolean,
        lists: List<MastodonList>,
        currentSource: ListWidgetSource?,
        onSelectAccount: () -> Unit,
        onSelectList: (MastodonList) -> Unit,
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val headerModifier = if (collapsible) {
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onSelectAccount)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                }
                Row(
                    modifier = headerModifier,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            account.displayName.ifBlank { account.username },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "@${account.username} · ${account.instanceUrl.removePrefix("https://")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (collapsible) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (expanded) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    when {
                        loading -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AppLoadingIndicator(size = 24.dp, strokeWidth = 2.5.dp, wavelength = 8.dp)
                                Text(
                                    stringResource(R.string.widget_loading),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        failed -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(R.string.widget_load_failed),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onSelectAccount) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }
                        }

                        lists.isEmpty() -> {
                            Text(
                                stringResource(R.string.widget_no_lists),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            )
                        }

                        else -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                            ) {
                                lists.forEach { list ->
                                    val selected = currentSource == ListWidgetSource(account.sessionId, list.id)
                                    val rowColor = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    }
                                    Surface(
                                        color = rowColor,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                            .clip(MaterialTheme.shapes.small)
                                            .selectable(
                                                selected = selected,
                                                onClick = { onSelectList(list) },
                                            ),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.List,
                                                contentDescription = null,
                                                tint = if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                list.title,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier.size(18.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun save(id: Int, state: ListWidgetState) {
        if (saving) return
        saving = true
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                if (id !in ListWidgetProvider.widgetIds(this@ListWidgetConfigureActivity)) return@withContext false
                val source = state.source ?: return@withContext false
                if (!model.isCurrent(source.sessionId)) return@withContext false
                ListWidgetStorage.write(this@ListWidgetConfigureActivity, id, state)
                if (!model.isCurrent(source.sessionId)) {
                    ListWidgetStorage.removeIfCurrent(this@ListWidgetConfigureActivity, id, state.generation)
                    ListWidgetProvider.render(this@ListWidgetConfigureActivity, id)
                    return@withContext false
                }
                ListWidgetProvider.render(this@ListWidgetConfigureActivity, id)
                ListWidgetRefreshWorker.enqueue(this@ListWidgetConfigureActivity, id)
                ListWidgetRefreshWorker.schedulePeriodic(this@ListWidgetConfigureActivity, id, replace = true)
                true
            }
            if (saved) setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            finish()
        }
    }

    companion object {
        internal fun intent(context: Context, id: Int): Intent =
            Intent(context, ListWidgetConfigureActivity::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                // A tap from Home should return to Home after this short activity finishes.
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
            }
    }
}

private data class ListWidgetSetupState(
    val accounts: List<AccountSession> = emptyList(),
    val selectedAccount: AccountSession? = null,
    val currentSource: ListWidgetSource? = null,
    val lists: List<MastodonList> = emptyList(),
    val loading: Boolean = true,
    val failed: Boolean = false,
)

private class ListWidgetSetupModel(
    private val auth: AuthRepository,
    private val timelines: TimelineRepository,
    private val loadCurrentSource: suspend () -> ListWidgetSource?,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ListWidgetSetupState())
    val state = mutableState.asStateFlow()
    private var listRequest: Job? = null

    init {
        viewModelScope.launch {
            val accounts = runCatchingCancellable { auth.getSessions() }.getOrDefault(emptyList())
            val currentSource = runCatchingCancellable { loadCurrentSource() }.getOrNull()
            mutableState.value = ListWidgetSetupState(
                accounts = accounts,
                currentSource = currentSource,
                loading = false,
            )
            val initial = accounts.firstOrNull { it.sessionId == currentSource?.sessionId } ?: accounts.firstOrNull()
            initial?.let(::select)
        }
    }

    fun select(account: AccountSession) {
        listRequest?.cancel()
        mutableState.value = mutableState.value.copy(
            selectedAccount = account,
            lists = emptyList(),
            loading = true,
            failed = false,
        )
        listRequest = viewModelScope.launch {
            val lists = timelines.getLists(account)
            val current = isCurrent(account.sessionId)
            mutableState.value = mutableState.value.copy(
                lists = if (current) lists.getOrDefault(emptyList()) else emptyList(),
                loading = false,
                failed = !current || lists.isFailure,
            )
        }
    }

    suspend fun isCurrent(id: String): Boolean {
        val selected = state.value.selectedAccount?.takeIf { it.sessionId == id } ?: return false
        return runCatchingCancellable {
            selected.hasSameCredentials(auth.getSessions().firstOrNull { it.sessionId == id })
        }.getOrDefault(false)
    }
}
