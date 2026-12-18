# コード構成

実装の入口を探すための地図。仕様そのものは[UI・機能仕様](ui-guidelines.md)と[開発ガイド](project-setup.md)、実装の境界は[実装ルール](../AGENTS.md)を正本とし、ここではファイルの責務だけを示す。

## パッケージ構成

`app/src/main/java/io/github/ponpokoo/mastodonclient/` 以下。

| パッケージ | 役割 |
| --- | --- |
| `core/` | 共通処理、画像、ネットワーク、設定、セキュリティ |
| `data/` | `local`（永続化）、`remote`（DTO・API）、`repository`（リポジトリ実装） |
| `domain/` | `model`、`repository`（インターフェース）、`session` |
| `feature/` | 画面単位。`common`、`compose`、`detail`、`emoji`、`login`、`main`、`media`、`notifications`、`profile`、`search`、`settings`、`status`、`tag`、`timeline`、`web` |
| `navigation/` | 画面遷移の定義と組み立て |
| `notification/` | Android通知の表示 |
| `ui/theme/` | テーマ |

Relayは `relay/`（Workers版は `relay/workers/`）にあり、Android側とは別に扱う。

## 大きなファイルの分割（2026-12-18）

750行を超えていた本番ファイル12件を、振る舞いと公開APIを変えずに責務単位へ分割した。状態の所有者は元のクラスに一本化し、切り出し先へは同じ `StateFlow` やスコープを渡す。副作用（`LaunchedEffect`、Mutex、世代管理）の位置と条件は変えていない。既存テストは無変更。

### data/repository

| ファイル | 責務 |
| --- | --- |
| `DefaultTimelineRepository.kt` | 公開窓口。委譲と進行順序 |
| `TimelineStatusCache.kt` | 投稿状態の共有キャッシュ。競合する更新の確定（版管理とロック）を集約 |
| `TimelineFeedReader.kt` | タイムライン取得 |
| `TimelineAccountOperations.kt` | アカウント系操作 |
| `TimelineNotificationOperations.kt` | 通知系操作 |
| `TimelineStatusOperations.kt` | 投稿操作 |
| `TimelineComposerResources.kt` | 投稿画面向けの資源取得 |
| `TimelineResponseMappers.kt` | 応答からドメインモデルへの変換 |

### feature/compose

| ファイル | 責務 |
| --- | --- |
| `ComposePostViewModel.kt` | 状態の所有者。初期化、アカウント切替、投稿、下書き、終了の進行順序 |
| `ComposePostUiState.kt` | UI状態の定義 |
| `ComposePostMedia.kt` | 添付メディアの処理 |
| `ComposePostReferences.kt` | 返信・引用などの参照 |
| `ComposePostSuggestions.kt` | 入力候補 |
| `ComposePostDraftMapping.kt` | 下書きとの変換 |
| `ComposePostScreen.kt` | 画面本体。状態、副作用、ダイアログ制御 |
| `ComposerBottomBar.kt` | 下部ツールバー（投稿ボタン含む） |
| `ComposerPostContext.kt` | 投稿先の文脈と参照の表示 |
| `ComposerTextFields.kt` | 本文などの入力欄 |
| `ComposerAttachments.kt` | 添付の表示 |

### feature/timeline

| ファイル | 責務 |
| --- | --- |
| `HomeTimelineScreen.kt` | ホーム画面の配線 |
| `TimelineTopBar.kt` | 上部バー |
| `AnnouncementsSheet.kt` | お知らせシート |
| `TimelineContent.kt` | 一覧の表示 |
| `TimelineViewModel.kt` | 状態の所有者。取得、更新、追加取得の進行順序 |
| `TimelineUiState.kt` | UI状態の定義 |
| `TimelineAnnouncements.kt` | お知らせの取得と既読 |
| `TimelineSavedViewport.kt` | 閲覧位置の保持 |

### その他

| 領域 | ファイル |
| --- | --- |
| `feature/emoji` | `EmojiPickerSheet.kt`（シート本体）、`EmojiPickerCategoryPage.kt`（カテゴリページ）、`EmojiPickerCategories.kt`（カテゴリ定義） |
| `navigation` | `AppNavigation.kt`（組み立て）、`TimelineDestination.kt`、`PostDestinations.kt`、`AccountDestinations.kt`、`CollectionDestinations.kt`、`SessionDestinations.kt`（遷移先の定義） |
| `feature/profile` | `ProfileHeader.kt`（組み立て）、`ProfileHeroHeader.kt`、`ProfileIdentitySection.kt`、`ProfileStatsGroup.kt`、`ProfileHeaderDetails.kt` |
| `feature/status` | `StatusMedia.kt`、`StatusMediaGrid.kt`、`StatusLinkPreview.kt`、`StatusCard.kt`（組み立て）、`StatusCardHeader.kt`、`StatusCardActionRow.kt`、`StatusCardReactions.kt` |
| `feature/settings` | `SettingsScreen.kt`（組み立て）、`SettingsDisplayItems.kt`、`SettingsConnectionItems.kt`、`SettingsComposerItems.kt`、`SettingsAccountItems.kt`、`SettingsRows.kt`（行の共通部品） |
| `feature/notifications` | `NotificationsContent.kt`（組み立て）、`NotificationListPage.kt`、`NotificationHeaders.kt`、`NotificationStatusQuote.kt` |

分割後も大きい本体は `HomeTimelineScreen.kt`（887行）と `TimelineViewModel.kt`（744行）で、配線と進行順序を担うため意図的に残している。再分割する場合は、状態の受け渡しが増える点と引き換えになる。
