package io.github.ponpokoo.mastodonclient.feature.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ponpokoo.mastodonclient.BuildConfig
import io.github.ponpokoo.mastodonclient.core.preferences.UserPreferencesStore
import io.github.ponpokoo.mastodonclient.feature.web.WebLinkLauncher
import kotlinx.coroutines.launch

internal const val USAGE_GUIDE_URL = "https://ponpokoo.github.io/nagisa-policy/guide/index.html"

internal data class AppUpdateNotice(val versionCode: Int, val highlights: List<String>)

internal val appUpdateNotice = AppUpdateNotice(
    versionCode = 40,
    highlights = listOf(
        "Material 3 Expressive のデザインとモーションをアプリ全体へ適用しました。上部バーや読み込み・プル更新の波形インジケーター、投稿カード、CW・閲覧注意メディア、投稿画面、初回案内・ログイン画面、確認ダイアログなどの見やすさと操作感を刷新しています。",
        "プロフィール画面のデザインを刷新しました。添付メディアがある投稿のURLカードもコンパクトに表示するよう改善しています。",
        "フォローリクエストの承認・拒否、および送ったフォローリクエストの送信取り消しに対応しました。",
        "プロフィールでの投稿操作後に固定投稿と表示順を維持するよう修正し、返信先の取得遅延による宛先・公開範囲のずれを防止しました。アプリ内の通知メッセージ表示時間も2秒に統一しています。",
    ),
)

/** Wait for persisted preferences before deciding which guide to show. */
@Composable
internal fun StartupGuide(
    store: UserPreferencesStore,
    eligible: Boolean,
    onSettings: (String) -> Unit,
    updateNotice: AppUpdateNotice = appUpdateNotice,
) {
    val preferences by store.preferences.collectAsStateWithLifecycle(initialValue = null)
    val saved = preferences ?: return
    if (!eligible) return

    val scope = rememberCoroutineScope()
    if (!saved.welcomeGuideCompleted) {
        WelcomeGuideDialog(
            onDismiss = { scope.launch { store.completeWelcomeGuide(BuildConfig.VERSION_CODE) } },
            onNotifications = { onSettings(SettingsPage.Notifications.name) },
            onTextSize = { onSettings(SettingsPage.Timeline.name) },
            onTheme = { onSettings(SettingsPage.Appearance.name) },
            onUsageGuide = rememberUsageGuideOpener(saved.openLinksInApp),
        )
    } else if (
        updateNotice.versionCode == BuildConfig.VERSION_CODE &&
        updateNotice.versionCode > saved.updateNoticeSeenThroughVersionCode
    ) {
        GuideDialog(
            title = "${BuildConfig.VERSION_NAME} の更新内容",
            dialogTag = "update_notice",
            dismissLabel = "閉じる",
            dismissTag = "update_notice_close",
            onDismiss = { scope.launch { store.dismissUpdateNotice(updateNotice.versionCode) } },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                updateNotice.highlights.forEach { highlight ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                        Text(
                            highlight,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberUsageGuideOpener(inApp: Boolean): () -> Unit {
    val context = LocalContext.current
    val launcher = remember(context) { WebLinkLauncher(context) }
    return {
        if (!launcher.open(USAGE_GUIDE_URL.toUri(), inApp = inApp)) {
            Toast.makeText(context, "リンクを開けるブラウザーが見つかりません", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun WelcomeGuideDialog(
    onDismiss: () -> Unit,
    onNotifications: () -> Unit,
    onTextSize: () -> Unit,
    onTheme: () -> Unit,
    onUsageGuide: () -> Unit,
) {
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    GuideDialog(
        title = "Nagisaへようこそ",
        dialogTag = "welcome_guide",
        dismissLabel = "はじめる",
        dismissTag = "welcome_start",
        onDismiss = onDismiss,
    ) {
        Text(
            "Push通知は設定からオンにしてください",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "アカウント・サーバーごとに対応が異なります。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        GuideLink("通知を設定する", "welcome_notifications", onNotifications)

        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = dividerColor)

        Text(
            "文字サイズやテーマを調整できます",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GuideLink("文字サイズ", "welcome_text_size", onTextSize)
            GuideLink("テーマ", "welcome_theme", onTheme)
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = dividerColor)

        Text(
            "使い方のQ＆Aは以下のサイトで確認できます",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(4.dp))
        GuideLink("使い方を見る", "welcome_usage", onUsageGuide, external = true)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GuideDialog(
    title: String,
    dialogTag: String,
    dismissLabel: String,
    dismissTag: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().testTag(dialogTag),
        ) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(16.dp))
                // Keep the completion action reachable on small screens and with large system fonts.
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    content()
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onDismiss,
                    shapes = ButtonDefaults.shapes(
                        shape = CircleShape,
                        pressedShape = RoundedCornerShape(12.dp),
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag(dismissTag),
                ) {
                    Text(
                        dismissLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GuideLink(
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    external: Boolean = false,
) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(
            shape = CircleShape,
            pressedShape = RoundedCornerShape(10.dp),
        ),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        modifier = modifier.heightIn(min = 36.dp).testTag(tag),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
        if (external) {
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = "サイトを開く",
                modifier = Modifier.size(15.dp),
            )
        }
    }
}
