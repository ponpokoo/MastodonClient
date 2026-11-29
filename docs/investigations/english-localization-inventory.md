# 英語表示の翻訳対象調査

2026-11-29 に作業ツリー（HEAD は `1da2456`）を静的に確認した。端末の言語設定に追従して Nagisa の表示を日本語・英語で提供するための、機能別の翻訳対象と調査手順を記録する。画面上の全状態の確認と、文字列ごとの英訳は実装時に行う。

[既定の文字列リソース](../../app/src/main/res/values/strings.xml)には、アプリ名 `Nagisa` と英語の表示文言（非日本語環境向けのフォールバック）を置き、日本語の表示文言を `res/values-ja/` に置く。[app/build.gradle.kts](../../app/build.gradle.kts) では、ビルド時に `res/values/strings.xml` から `values-en/strings.xml` を自動生成して優先言語リストに英語が日本語より先に含まれる環境（例: `ko-KR, en-US, ja-JP` や `en-US, ja-JP`）でも `res/values-ja/` ではなく英語が選ばれるようにし、あわせて `localeFilters`（`en`, `ja`）、`generateLocaleConfig = true`、`bundle.language.enableSplit = false` と [resources.properties](../../app/src/main/res/resources.properties)（`unqualifiedResLocale=en`）で言語選択・ライブラリ文言の混在防止・AAB 同梱を行う。投稿に設定する言語コードは、投稿画面での選択やサーバー側の既定値に従う。[Android のローカライズガイド](https://developer.android.com/guide/topics/resources/localization)

## リソース化のルール

- **キーの命名。** 小文字の `snake_case` で、`<画面・機能>_<対象や役割>[_<状態や用途>]` を基本にする。既存の `login_title`、`login_server_domain_hint`、`login_error_invalid_domain` が例。画面をまたいで用途と意味が同じ操作は `action_back` のような共通キーを使う。同じ日本語でも、英語で意味や用途が異なる文言には個別のキーを付ける。
- **表示時の解決。** Compose は `stringResource()` / `pluralStringResource()`、Android通知などの表示処理は `Context.getString()` / `getQuantityString()` で解決する。ViewModel が表示文言を選ぶ場合は、ログインと同じく UI 状態に `@StringRes` の ID と必要な引数を持たせる。引数が不要な文言は ID だけで扱える。
- **データ・ドメイン層のエラー。** 既存の失敗の種類、状態、値を優先して使い、ViewModel や表示側で文言に対応付ける。アプリ固有のエラーを判別する情報が足りない場合は、必要な経路にだけ失敗の種類や引数を追加する。内部診断の `Throwable.message`、ユーザーやサーバーから受け取った本文はそれぞれの用途に沿って扱う。エラーを置換するときは表示先を確認し、既存の日本語で区別している失敗や再試行案内を維持する。
- **可変部分。** 人名や件数を含む表示は文全体を移し、`%1$s` や `%2$d` のように位置と型を指定する。単複が関わる件数には `plurals` を使う。表示時の日時と数値の区切りは端末言語に合わせる対象として扱う。

## 実装の3段階

| 段階 | 作業 | 完了条件 |
| --- | --- | --- |
| 1. 日本語のままリソース化 | `res/values/` へ移行する。1回の変更は1画面または関連する小さな機能に絞る。設定なら「設定トップと外観」「通知設定」のように分ける。固定文言を先に置換し、表示経路を追う必要があるエラー・通知・日時は関連機能の中で独立した変更にできる | 日本語の文言、句読点、改行、書式、レイアウトを維持する。対象内に残った日本語を検索して用途を確認し、範囲に応じたコンパイル・既存テスト、代表状態での表示確認を行う |
| 2. 英訳（`values`）と日本語（`values-ja`）・書式確認 | 同じキーで英訳を用意して `res/values/` へ置き、日本語を `res/values-ja/` に配置して、操作・状態名の訳語をそろえる。日本語固定だった日時・数値・投稿言語名の表示は英語向けの書式にも対応させる | 日英のキー、リソース種別、プレースホルダーの引数番号と型を照合する。語順の入れ替えを許容し、英語の `one` と `other` を確認する。リソースコンパイルと lint で欠落や書式の不整合を確認する |
| 3. 英語ロケールでの画面確認・調整 | 端末を英語に切り替え、下の機能別一覧を使って全画面を一巡する。エラー、空状態、ダイアログ、長押し、読み上げ、Android通知も確認する | 見切れ、折り返し、ボタン操作、訳漏れを解消する。レイアウトを調整した画面は日本語でも確認し、未対応言語に対する既定表示と Google Play 配布構成での言語切替を確認する |

段階1の各変更では、先に対象画面と表示元を特定し、同じ画面の文言をまとめて移す。ログイン画面を実装例とし、各変更の確認範囲は [開発ガイド](../project-setup.md#変更範囲に応じた確認) に従う。

## 機能別の翻訳対象

表の実装ファイルは [Kotlin 本体](../../app/src/main/java/io/github/ponpokoo/mastodonclient/) からの相対パス。各画面の通常表示に加え、初期・空・読み込み中・通信失敗・未対応・再試行・完了の各状態、ダイアログ、長押しメニュー、読み上げ文言を確認する。

| 利用箇所 | 翻訳対象 | 主な確認先 |
| --- | --- | --- |
| ログイン・初回起動 | サーバー入力のヒント、候補、ブラウザー認証への案内、URL検証・認証失敗、初回ガイド・アプリの更新案内 | `feature/login/InstanceLoginScreen.kt`、`LoginViewModel.kt`、`feature/settings/WelcomeGuideDialog.kt`、`core/network/InstanceUrlNormalizer.kt` |
| ナビゲーション・共通操作 | タブ名、戻る・閉じる・更新・検索、読み上げ用ラベルと操作、スナックバー・Toast、リンク操作・外部ブラウザー起動の失敗 | `navigation/AppNavigation.kt`、`feature/timeline/MainTabBar.kt`、`feature/common/`、`feature/web/` |
| ホーム・探索・検索・タグ | タイムライン種別、新着・未取得区間・追加読み込み、検索のヒントと結果種別、探索の投稿人数、タグのフォロー、サーバーからのお知らせ画面の見出し・取得失敗 | `feature/timeline/`、`feature/search/`、`feature/tag/` |
| 投稿カード・投稿詳細 | 返信・引用・ブースト・お気に入り・ブックマーク・固定・削除・報告、CWとフィルター警告、長文の展開、リアクション一覧、投票結果・締切、添付・操作の読み上げ | `feature/status/`、`feature/detail/`、`feature/common/StatusActionsViewModel.kt`、`StatusInteractionsViewModel.kt` |
| 投稿作成・下書き | 新規・返信・引用・編集、公開範囲、投稿言語の名前、添付・ALT入力、投票の選択肢と期間、下書きの保存・削除・再開、送信・アップロードの状態と失敗 | `feature/compose/`、`domain/model/PollConfiguration.kt`、`data/local/DraftMediaDataSource.kt`、`DraftMediaFiles.kt` |
| 絵文字・メディア | 絵文字のカテゴリ・検索・履歴・お気に入り、絵文字の読み上げ名、画像保存・閲覧、動画・音声の再生ボタンや状態の読み上げ | `feature/emoji/EmojiPickerSheet.kt`、`EmojiPickerState.kt`、`EmojiPickerHost.kt`、`feature/media/` |
| 通知・フォロー申請 | 通知の種類ラベル、まとめ通知の説明・件数、新着、空・取得失敗、フォロー申請の承認・拒否 | `feature/notifications/` |
| プロフィール・一覧 | プロフィール見出し・編集・画像変更、フォロー関係、投稿やフォロワー等の件数、アカウント切り替え・削除、リストと保存済み投稿 | `feature/profile/`、`feature/main/MainSessionViewModel.kt`、`feature/common/AccountSwitchDialog.kt`、`AccountRemovalButton.kt` |
| 設定・モデレーション | 設定項目のタイトルと説明、外観・表示・メディア・通信・通知・投稿・アカウントの各設定、キャッシュ削除、ミュート・ブロック・フィルター、ライセンス画面と公開ポリシーへのリンクのラベル | `feature/settings/`、`feature/common/AccountModerationMenu.kt`、`data/local/AppMaintenanceDataSource.kt` |
| Android通知 | 通知チャンネルの名前・説明、取得した通知からアプリで組み立てる通知タイトル | `notification/NotificationPollingScheduler.kt`、`NotificationPollingJobService.kt` の `notificationTitle`、`SystemNotificationDataSource.kt` |

## 画面以外で作られる文言

- **エラーと操作結果。** `TimelineViewModel`、`ComposePostViewModel` などは例外の `message` を画面状態に渡す。`DefaultTimelineRepository`、下書き・プロフィール画像のデータソースなどを起点に、利用者まで届く経路を追う。公開範囲・フィルターなどの同期エラーを持つ `DefaultServerAccountSettingsRepository` と、通知の設定状態を持つ `DefaultPushControlRepository` も対象。ログインの `LoginViewModel` は入力検証・接続・認証の失敗をリソース ID として渡す。
- **Android通知の生成元。** `SystemNotificationDataSource.showNotification` は通知種別とアカウント名から英訳対象のタイトルを組み立てる。`showPush` は受信したタイトル・本文を使うため、翻訳対象は前者のアプリ生成文とチャンネルの文言。通知チャンネルは、新規インストール時と、作成済みの端末で言語を切り替えて次の通知を受けたときの両方を確認する。
- **組み立て文と読み上げ。** 人名・件数・対象名を埋め込む文は、言語ごとに語順を調整できるよう文全体をリソースにする。表示の短いラベルと、件数や操作結果まで含む読み上げ文は、用途ごとに確認する。

## 日時・数値・言語名

| 対象 | 現在の表示 | 英語対応時に確認すること |
| --- | --- | --- |
| 相対時刻と一覧の日付 | `RelativeTime.kt` で「今」「分前」「時間前」「日前」、年月日を組み立てる | 分・時間・日を複数形リソースにし、日付は端末言語に合わせる。年を表示する条件とタイムゾーンを確認する |
| 詳細・下書き・投票・フィルター・プロフィールの日付 | `StatusDetailScreen.kt`、`DraftListItem.kt`、`PollCard.kt`、`ProfileHeader.kt` に日本語固定のロケールや書式がある。`ServerFilterEditor.kt` は既定ロケールを参照するが書式は固定 | 日付順、年の有無、時刻、当日と過去の日付の違いを確認する |
| 件数・割合・省略表示 | 投稿や検索結果の件数、新着・通知の集約、投票結果、`ProfileHeader.kt` の `Locale.JAPAN` と `StatusCard.kt` の `Locale.US` | 件数は 0・1・2・桁区切りが付く値、割合と省略表示は小数・桁の境界を確認する。英語で名詞を伴う件数は単複を確認する |
| 投稿言語の表示名 | `PostLanguageDialog.kt` は `Locale.JAPANESE` で言語名を取得する | 現在の表示言語で言語名を出す。既存の選択値、サーバー既定を使う選択肢、名前が取得できない言語コードの表示を確認する |

## 原文を使う項目と別途確認する項目

- 投稿・ALT・プロフィール・サーバーのお知らせ本文・リスト名・サーバー名・絵文字のショートコード・ライセンス本文は、利用者、サーバー、権利者が提供した内容を表示する。
- コードコメントと、ローマ字とひらがなの対応表を持つ `feature/emoji/JapaneseEmojiSearch.kt` は翻訳対象から除く。ピッカーの見出し・検索欄・読み上げ用ラベルは機能別の一覧に含める。
- APIや保存に使う言語コード・列挙値・ID、内部ログは検索結果に含まれ得る。利用者への表示がある値は、その画面用ラベルを確認する。開発用診断表示とテストデータは製品版の調査範囲外とする。
- 公開操作ガイド、ポリシー本文、Google Playのストア掲載文はアプリの文字列リソースとは別に管理されている。アプリ内の案内とリンクラベルは今回の調査範囲。リンク先とストア掲載文の英語版は別途確認する。[公開リンクと開発資料](../index.md) · [Google Play更新ワークフロー](../google-play-publication-workflow.md)

## 翻訳候補の再調査

リポジトリのルートから、ハードコードされた日本語、エラーの受け渡し、日時書式、通常の `Text` 以外の表示箇所を検索する。翻訳候補を数える最初のコマンドでは、本体 Kotlin を対象に、コメントで始まる行と絵文字検索の対応表を除く。

```powershell
$source = 'app/src/main/java/io/github/ponpokoo/mastodonclient'
rg -l --pcre2 -g '!JapaneseEmojiSearch.kt' '^(?!\s*(?://|/\*|\*\s))[^\r\n]*"[^"\r\n]*[ぁ-ゖァ-ヺ一-龯]' $source
rg -n '(error|exception|it)\.message|localizedMessage|setContentTitle|setContentText|NotificationChannel' $source
rg -n 'DateTimeFormatter|NumberFormat|Locale\.(JAPAN|JAPANESE|US|getDefault)' $source
rg -n 'contentDescription|stateDescription|onClickLabel|CustomAccessibilityAction|Toast\.makeText|showSnackbar' $source
```

最初のコマンドは見直し時点で113ファイルに一致した。候補には例外など表示されるか確認が必要な文字列が含まれる。行末のコメントやブロックコメントの本文は、候補を読むときに除く。変数経由の文言や ASCII のみのラベルは、画面・通知・エラーの経路からも確認する。

Google Play配布版で言語を確認する手順の背景は [Android App Bundle の言語配信](https://developer.android.com/guide/app-bundle/configure-base#handling_language_changes) を参照する。
