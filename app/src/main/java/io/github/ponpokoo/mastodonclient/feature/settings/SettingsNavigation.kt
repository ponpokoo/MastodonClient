package io.github.ponpokoo.mastodonclient.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import io.github.ponpokoo.mastodonclient.core.preferences.AppPreferences
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.feature.common.toShape
import io.github.ponpokoo.mastodonclient.navigation.animatedScreen
import io.github.ponpokoo.mastodonclient.navigation.ScreenNavHost

internal enum class SettingsPage(val title: String, val description: String) {
    Root("設定", ""),
    Appearance("外観", "ライト・ダーク・端末のテーマ"),
    Timeline("タイムライン表示", "文字・アイコン・操作の並びとプレビュー"),
    Media("メディア", "GIF・動画の自動再生"),
    Connection("タイムラインと通信", "ストリーミング・更新時の動作"),
    Notifications("通知", "通知の受け取り方・Android通知の表示"),
    Composer("投稿", "公開範囲・ALT確認・ボタンの並び"),
    Moderation("ミュート・ブロックの管理", "ワードミュート・ミュート中・ブロック中・サーバーのフィルター"),
    Accounts("アカウント管理", "登録済みアカウント・並び替え・追加・削除"),
    Storage("ストレージ", "画像キャッシュの削除"),
    About("このアプリについて", "バージョン・ライセンス・プライバシーポリシー"),
    Licenses("ライセンス", ""),
}

@Composable
fun SettingsScreen(
    store: UserPreferencesStore,
    activeSession: AccountSession?,
    sessions: List<AccountSession>,
    maintenance: SettingsMaintenanceViewModel,
    onBack: () -> Unit,
    onLogout: (AccountSession) -> Unit,
    onAddAccount: () -> Unit,
    preferences: AppPreferences,
    pushSettings: PushSettingsViewModel? = null,
    moderation: ModerationManagementViewModel? = null,
    onMoveAccount: (String, String?) -> Unit = { _, _ -> },
    changingAccountOrder: Boolean = false,
    accountOrderError: String? = null,
    licenses: LicensesViewModel? = null,
    posting: PostingSettingsViewModel? = null,
    initialPage: String = SettingsPage.Root.name,
) {
    val nav = rememberNavController()
    var initialPageOpened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(initialPage) {
        if (!initialPageOpened) {
            initialPageOpened = true
            SettingsPage.entries.firstOrNull { it.name == initialPage && it != SettingsPage.Root }?.let {
                nav.navigate(it.name) { launchSingleTop = true }
            }
        }
    }
    ScreenNavHost(
        navController = nav,
        startDestination = SettingsPage.Root.name,
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
    ) {
        SettingsPage.entries.forEach { page ->
            animatedScreen(page.name) {
                if (page == SettingsPage.Licenses && licenses != null) {
                    LicenseTextScreen(licenses, onBack = { nav.popBackStack() })
                } else if (page == SettingsPage.Moderation && moderation != null) {
                    ModerationManagementScreen(
                        moderation,
                        onBack = { nav.popBackStack() },
                        avatarShape = preferences.timelineDisplay.avatarIconShape.toShape(),
                    )
                } else {
                    SettingsPageContent(
                        page = page,
                        onPage = { nav.navigate(it.name) { launchSingleTop = true } },
                        maintenance = maintenance,
                        store = store,
                        preferences = preferences,
                        activeSession = activeSession,
                        sessions = sessions,
                        onBack = { if (page == SettingsPage.Root) onBack() else nav.popBackStack() },
                        onLogout = onLogout,
                        onAddAccount = onAddAccount,
                        pushSettings = pushSettings,
                        onMoveAccount = onMoveAccount,
                        changingAccountOrder = changingAccountOrder,
                        accountOrderError = accountOrderError,
                        posting = posting,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CacheSettings(viewModel: SettingsMaintenanceViewModel) {
    val state by viewModel.cacheState.collectAsStateWithLifecycle()
    var confirm by rememberSaveable { mutableStateOf(false) }
    val pillShapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(10.dp))
    Column(Modifier.padding(20.dp)) {
        Text("画像キャッシュ", style = MaterialTheme.typography.titleMedium)
        Text(
            "読み込んだ画像の一時データを削除します。アカウント・設定・下書きは保持されます。画像は表示時に再取得します。",
            Modifier.padding(vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        FilledTonalButton(
            onClick = { confirm = true },
            enabled = !state.isClearing,
            shapes = pillShapes,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
        ) {
            if (state.isClearing) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(if (state.isClearing) "削除中…" else "キャッシュを削除")
        }
        state.message?.let { Text(it, Modifier.padding(top = 12.dp)) }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("画像キャッシュを削除しますか？") },
            text = { Text("アカウント・設定・下書きは削除されません。画像の再取得には通信が発生します。") },
            confirmButton = {
                Button(
                    onClick = { confirm = false; viewModel.clearCache() },
                    shapes = pillShapes,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("削除") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("キャンセル") } },
        )
    }
}
