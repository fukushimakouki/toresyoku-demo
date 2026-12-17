# トレ食 — 公開デモ版

元のトレ食の main から、実行に必要なコードを独立したリポジトリにコピーした公開体験版です。元リポジトリの履歴・実データ・認証鍵・APIキー・発表資料は含めていません。

## すぐに体験する
- [GitHub Pages の設定・公開状況](https://github.com/fukushimakouki/toresyoku-demo/settings/pages)
- `docs/` に本家と同じログイン・新規登録・ダッシュボードの画面を収録。静的Webサーバーでも配信できます（例: `python -m http.server 8000 --directory docs`）。
- ログイン画面はデモ専用ID `demo` と固定パスワード `demo1234` が入力済みです。新規登録も架空の情報で体験できます。パスワードは変更不可で、保存・送信しません。
- ブラウザ版のデータは各端末の localStorage でユーザーID別に保存し、セッションは sessionStorage で模擬します。実際の認証・APIキー・DBは不要です。

## Java版の実行（元の構成）
Java 21、Gradle 9.7.1、Spring Boot、Thymeleaf、MyBatis、MariaDBを使用します。安全上、元リポジトリのGradle Wrapper JARはコピーしていません。公式Gradleをインストールして実行するか、`gradle wrapper --gradle-version 9.7.1` でWrapperを再生成してください。

1. MariaDBを起動し、`db/schema.sql` をインポート（新規の **toresyoku_demo** DB を作成）。
2. 必要に応じて `DEMO_DB_USER` と `DEMO_DB_PASSWORD` を環境変数で設定。
3. `gradle bootRun`（Wrapper再生成後は Windows: `gradlew.bat bootRun`、macOS / Linux: `./gradlew bootRun`）。
4. http://localhost:8080/ で新規登録して体験。

APIキーと外部AIの設定は不要です。初期設定ではモックが有効で、AI接続確認画面は無効です。公開サーバーとして運用する場合は、別途本番向けの認証・DB・インフラ構成が必要です。

## AIの仕組み
Java版：
`ChatController → ChatProfile + ChatContext + ChatHistoryService → AiPromptBuilder → GeminiService → DemoAiProvider（モック）→ AiResponseParser → ChatHistoryService / ChatMenuCheckService → 記録・振り返り`

- APIの入出力形式やプロンプト構築、記録・実施チェック・達成率を維持。
- 実際の生成AIの代わりに、希望やプロフィール、履歴・達成率に応じたサンプルJSONを返します。
- 本来の Gemini / Claude クライアント実装も仕組みを理解するために残しています。デモ版の既定設定に本物のAPIキーはありません。
- Java版のカロリー自動推定は元のモック仕様通り手入力を案内。ブラウザ版は架空のサンプル値で反映を体験できます。
- 参考動画はAPIキーなしで検索リンク等を利用。ブラウザ版も本家と同じOpen-Meteoの北九州市天気演出を使い、取得できない場合は通常表示に戻ります。
- すべてのデモ値は機能確認用で実際の栄養・健康判断には使用しないでください。個人情報も入力しないでください。

## 検証
ブラウザ版：`node --test tests/browser-demo.test.cjs`。Java版の検証は `gradle test`（MariaDBが必要なテストあり）。今回はGradleの配布ファイル取得が実行環境で行えず、Javaのビルド・テストは未確認です。
