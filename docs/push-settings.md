# Push通知の設定と購読管理

ハイブリッド方式のAndroid受信・差分同期を実装し、2026-10-08に本番Relayを切替済み。切替時点では対応APKの配布は未完了。
以下は現行の購読ライフサイクル。能力確認・旧fetch終了・移行の条件は
[採用仕様](../relay/workers/hybrid.md#採用後の対応と確認)と[ADR 0013](adr/0013-adopt-hybrid-push-delivery.md)を参照する。

現在の購読状態管理・再認証・解除・再開を定義する。利用者向けの通知動作は[UI・機能仕様](ui-guidelines.md)、
Firebase設定・トークン取得・受信・復号・表示は[Android接続と受信処理](push-reception.md)、
Relayとの通信形式は[Relay共通契約](relay-protocol.md)を参照する。
過去の検証結果は末尾に確認時点と範囲を分けて残す。現行版の確認結果へ読み替えない。

## 利用者向けの動作

- 設定 → 通知と通信に、設定トップで選択中のアカウントに対する「プッシュ通知」スイッチを表示。
  準備中・オフ・再認証待ち・登録中・有効・解除待ち・エラーを表示する。
  ログアウト済みアカウントの解除待ち購読が残っている場合は、同じ画面の下段（「すべてのアカウントに適用」の後）に案内と「解除を再試行」ボタンを表示する。
- Relayの接続設定がないビルドでは「準備中」と表示し、有効化を禁止する。
  起動中のAndroid通知・定期確認通知は引き続き利用できる。
- 有効化時はAndroid 13以上の通知許可を確認する。
  `push`権限がない既存アカウントには再認証ボタンを表示する。
- 再認証では`read write push`を要求する。インスタンスとアカウントIDを照合し、
  別アカウントや権限不足の結果でログイン情報を置き換えない。
  正常終了時はセッションIDと選択中のアカウントを維持して認証情報を更新し、通知設定画面に留まる。
  閲覧中アカウントの再認証では、旧認証情報の処理をキャンセルして新しい認証情報で再取得・再接続する。
  別アカウントの再認証では閲覧中アカウントを切り替えない。登録に失敗した場合は同じ画面で再試行できる。
- 通常のログインは従来どおり`read write`を要求する。

## Mastodonとの接続順序

1. Web Push鍵とRelay登録用秘密値を端末に保存する。新規購読ではNotifications APIの最新1件から
   差分同期の開始位置も暗号化保存する。取得失敗時は購読作成へ進まず、同じ鍵で再試行する。
2. 対象サーバーの`/api/v2/instance`から`configuration.vapid.public_key`を取得する。
   項目欠落・404だけ購読応答での鍵取得を許し、401／403・通信失敗は登録エラーにする。
3. Relay v2へ公開鍵とFCMトークンを登録し、endpointを保存する。鍵未取得なら仮登録にする。
4. Mastodonの既存購読を照合し、必要ならWeb Push購読を登録する。
   応答の`server_key`を優先し、欠落時だけ事前取得した鍵を使う。
5. 正規化した鍵を管理用認証と保存済みrevisionでRelayへ確定し、成功後に有効状態へ移行する。

鍵をどちらのAPIからも取得できない場合は有効にしない。仮登録中に発生した通知は欠落し得る。
応答消失後は保存済みID・鍵・endpointを再利用し、既存購読のGET照合で不要なPOSTを避ける。
既存v1の保存情報は鍵なし・revision 0として読み、新Relay v2へ移行する。
旧Relay・ローカル模擬v1への自動フォールバックは行わない。
[鍵更新と互換性の判断](adr/0010-relay-subscription-key-binding.md)も参照する。

通信前に進捗を保存し、途中でプロセスが終了しても同じキーで再開できるようにする。
MastodonのGETが404なら現在の購読なしとして扱うが、API非対応かどうかは別の判定が必要。
401／403を購読なしと誤認して再登録を繰り返さない。
POSTは既存購読を置き換えるため、取得・照合と明示的な有効化操作の上で使用する。
`DefaultPushRegistrationRepository`は同じ要求の再呼び出しで保存済みの進捗から再開する。
起動・前景復帰・トークン変更時の再開と前景中の再試行は購読管理から接続済み。別endpointの既存購読はエラーとし、無断で置換しない。
同じendpointで通知設定を変更する場合のみ再登録する。
保存済みのセッション認証情報のフィンガープリント・Relay識別子を照合し、不一致では通信しない。
再認証時の旧購読の解除と移行は、後述の「保存・解除・再開」に従う。

解除は端末の状態を解除中に保存し、Relay → Mastodon → ローカル保存情報の順で行う。
解除中にした直後にアカウントの同期Workを取り消す。同期位置・要求世代は購読と一緒に削除する。
既存購読の開始位置初期化と回復の制約は[差分同期](push-reception.md#ハイブリッドの差分同期と欠落回復)と
[ADR 0014](adr/0014-android-hybrid-push-sync.md)を参照する。
Mastodon側は保存済みendpointと一致する購読だけを削除する。
ログアウト前に解除待ち情報を保存する。保存内容と再試行の条件は[保存・解除・再開](#保存解除再開)を参照する。
GET照合とPOST／DELETEの間の外部クライアントによる変更には、Mastodon APIに条件付き更新がないため
原子的な保護を提供しない。アプリ内の処理は共通Mutexで直列化する。

## 保存・解除・再開

`DefaultPushControlRepository`が希望する設定と購読状態を調整する。

Fedibirdの絵文字リアクションは、インスタンス情報の`fedibird_capabilities`に
`emoji_reaction`がある場合だけ`data[alerts][emoji_reaction]=true`で購読する。
ホスト名やバージョン文字列では判定せず、通常のMastodonへ独自の通知種類を送らない。
Pleroma／Akkoma互換ではNodeInfoの`pleroma_emoji_reactions`を確認できた場合だけ
`data[alerts][pleroma:emoji_reaction]=true`を追加する。コロン付き通知名はこの1種類だけ許可する。
機能情報は通知一覧と共通のサーバーURL別キャッシュを使う（24時間）。期限後の再確認に失敗しても、前回確定した追加Pushの対応情報を維持し、失敗を理由に購読から外さない。失敗は永続保存せず、5分後から再試行できる。
判定と再確認の詳細は[通知の対応判定](ui/notifications.md#リアクション通知の対応判定)を参照する。
Pleroma互換では通常通知の共通購読項目（mention・favourite・reblog・follow）を使い、follow_requestはfollowへ統合する。古い実装が購読結果からpollを落とすため、この系統の投票終了Pushは今回購読しない。通常のMastodon／Fedibirdの購読項目は従来どおり。根拠は[Pleromaの購読保存処理](https://github.com/pleroma-social/pleroma/blob/develop/lib/pleroma/web/push/subscription.ex)。
新規購読と既存購読の再照合の両方に適用し、更新後のアプリ起動時のトークン同期で反映する。
追加通知種別が400／422で拒否された場合は、通常通知だけで1回再登録する。追加種別が応答に反映されない場合も通常通知の購読を維持し、追加Pushだけを次の対応情報の再確認まで停止する。REST通知の対応判定は変えない。機能が無効化された場合は、既存購読を通常通知だけで更新する。
購読のendpoint・暗号鍵・Relay登録IDは維持する。再認証やRelayの更新は不要。
受信側は通知種類による除外をせず、復号したタイトル・本文を既存の共通通知処理へ渡す。

根拠: Fedibird公式の[Push購読パラメーター](https://github.com/fedibird/mastodon/blob/fedibird/app/controllers/api/v1/push/subscriptions_controller.rb)と
[公開機能情報](https://github.com/fedibird/mastodon/blob/fedibird/app/serializers/rest/instance_serializer.rb)、
[Pleroma](https://docs-develop.pleroma.social/backend/development/API/differences_in_mastoapi_responses/#push-subscription)と
[Akkoma](https://docs.akkoma.dev/develop/development/API/differences_in_mastoapi_responses/#push-subscription)のPush購読仕様。

`secure_push_control` DataStoreに設定、FCMトークン、解除待ち情報をAndroid Keystoreで
暗号化保存する。このファイルはバックアップと端末移行の対象外。

無効化・ログアウト・再認証の前に解除待ちを保存し、受信側の購読状態を解除中にする。
`PushIntent.cleanup` には旧 `AccountSession` 全体を保存する。セッションID、インスタンスURL、
アカウントID、ユーザー名、表示名、アイコンURL、アクセストークン、OAuthスコープが含まれる。
購読鍵やRelay管理トークンは別の暗号化された購読記録に保持する。
解除に失敗すると待ち状態を維持し、保存済みのRelay登録情報と旧セッションを使って
Relayの配送停止とMastodon購読解除を再試行する。解除が完了すると解除待ちの旧セッションを削除する。
ログアウト時に通信が失敗してもローカルのログアウトは完了する。
保存に失敗した場合はログアウトを中止し、エラーを表示する。

解除待ちの保存期間に上限はない。解除が成功しない間は旧セッションの保持が続く。
保存期限と恒久的な失敗時の終了条件の決定は保留する。
[アカウント削除調査](investigations/account-removal-data-retention.md#4-push解除待ちの保存期間に上限がない)を参照する。

再認証は旧購読の解除完了後に開始する。ブラウザーで認証中、または中断後に
アプリへ戻った際、古い認証情報で再登録しない。再認証をやり直すかスイッチをオフにできる。

アプリ起動・前景復帰時に保存した処理を再開する。前景中は登録中・エラー・解除待ちが
ある場合だけ30秒ごとに再試行する。画面の再試行ボタンでも実行できる。
購読解除専用の背景での定期再試行は未実装。FCMトークン同期Workerも
起動時・トークン変更時に解除待ちを再確認する。

有効な購読もプロセス起動後の初回照合と、前景復帰等の照合で前回成功から6時間以上経過した場合に
サーバー鍵を再取得する。FCMトークン変更時も再照合する。背景での定期的な鍵取得は行わない。
鍵変更時は同じendpointを維持して新鍵へ切り替える。旧鍵による送信は以後拒否される。

## FCMとの接続境界

`PushRuntime`はFirebase設定とビルド時のRelay URLから接続設定を初期化する。
`PushRuntime.configureTransport(relay, token)`は検証環境でHTTPSのRelayとトークンを渡すための明示的な接続設定。
`PushRuntime.onTokenChanged(token)`でトークンを更新する。トークン変更は有効化済みの全アカウントに反映する。
接続設定はプロセスごとに初期化する必要がある。保存済みRelayは解除・既存購読の更新に使用する。

FirebaseとRelay URLが設定されたビルドはPushを有効化できる。未設定のビルドでは「準備中」と表示する。
SDKからのトークン取得、起動時・トークン変更時の同期は[Android接続と受信処理](push-reception.md#fcmトークン取得と同期)を参照。
Push表示は前景通知設定に従う。Push有効時も定期確認通知は補助として動作する。起動時の即時確認を含むスケジュール調整は残課題。

## 過去の検証記録

以下は当時のコード・設定・確認範囲の記録。今回の文書整理ではテストを再実行していない。

### 2026-09-21：購読管理・再認証

- 購読管理の単体テスト8件：未設定、権限不足、複数アカウントのトークン更新、
  オフライン解除の復元、無効化、再認証中の再登録抑止、キャンセルからの再開。
- 単体テスト全体130件成功、失敗・エラーなし。Debugビルド成功。
- Pixel_10a AVD / Android 17で再認証テスト4件成功。
  HTTP応答は端末内で差し替え、AndroidのURI処理と認証フローを検証した。
- 設定操作2件と、Keystore・復号・通知表示・重複排除の回帰1件も成功。
- Android 17で古いEspressoの入力API呼び出しが失敗したため、テスト用の
  Espressoを3.7.0、AndroidX JUnitを1.3.0へ更新した。
  アプリを起動する既存テストには通知許可の事前付与を追加した。
- 更新後の端末テスト全体はGradle成功、25件中23件成功。
  ホームの既存2件はログイン済みセッションがないため`AssumptionViolatedException`で対象外。
  XMLはこの2件をfailureとして出力するが、Gradleは前提条件未充足として扱う。
- この検証段階では実Mastodonのブラウザー認証、実FCM送信、物理端末での配送条件は未確認。後の公開Relay接続・実配信の記録は[受信処理の過去の検証記録](push-reception.md#過去の検証記録)を参照。

### 2026-09-23の文書更新時点：絵文字リアクション

確認日の個別記録はないため、記載を追加したコミット`e459f74`の日付を記録時点として示す。

修正後、Push・Instance関連の単体テストとDebugビルドが成功。
既存購読への追加・応答消失後の再開、通常サーバーとの分離、暗号化されたリアクション通知の
復号から表示処理への引き渡しを確認した。実際の絵文字リアクション通知の到着も利用者が確認済み。

## 参照

- [Mastodon OAuth](https://docs.joinmastodon.org/methods/oauth/)
- [Mastodon Push API](https://docs.joinmastodon.org/methods/push/)
- [AndroidX Testの変更履歴](https://developer.android.com/jetpack/androidx/releases/test#espresso-3.7.0)
