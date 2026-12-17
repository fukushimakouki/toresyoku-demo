package com.example.toresyoku.service;

/**
 * Gemini 呼び出しに失敗したことを表す。呼び出し側でフォールバック判断に使う。
 *
 * <p>失敗の原因を {@link Reason} で持つ。画面には「APIが使えないのか、それ以外か」を
 * {@link Kind} で一目で分かるように出す（/ai-status とチャット・提案のエラー表示）。
 */
public class GeminiException extends RuntimeException {

    /** 原因の大分類。画面の色分けに使う。 */
    public enum Kind {
        /** 設定・キー・上限の問題。直すか待つかしないと何度やっても失敗する。 */
        API("APIが使えない"),
        /** ネットや Gemini 側の一時的な問題。少し待てば直ることが多い。 */
        CONNECTION("通信・混雑"),
        /** API には届いたが、返ってきた中身が使えなかった。 */
        RESPONSE("AIの返答"),
        OTHER("その他");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** 失敗の原因。label は見出し、hint は次にやること。 */
    public enum Reason {
        NO_KEY(Kind.API, "APIキーが未設定",
                "secrets.properties に gemini.api-key を書いて、アプリを再起動してください。"),
        KEY_INVALID(Kind.API, "APIキーが使えない",
                "キーの貼り間違い・削除・無効化がないか、Google AI Studio で確認してください。"),
        QUOTA(Kind.API, "利用上限に達した",
                "無料枠の上限です。1分あたりの上限なら少し待てば戻ります。1日の上限なら日本時間の16〜17時ごろに回復します。"),
        CREDIT(Kind.API, "前払い残高が切れた",
                "課金の前払い残高が0です。待っても戻りません。AI Studio の Billing で残高を足すか、別のキーに差し替えてください。"),
        MODEL_NOT_FOUND(Kind.API, "モデルが見つからない",
                "application.properties の gemini.model / gemini.fallback-model の名前を確認してください。"),
        OVERLOADED(Kind.CONNECTION, "Gemini側が混雑・不調",
                "Google側の一時的な問題です。少し待ってからもう一度試してください。"),
        TIMEOUT(Kind.CONNECTION, "応答が時間切れ",
                "Geminiの返事が遅すぎました。混雑していることが多いので、少し待ってからもう一度試してください。"),
        NETWORK(Kind.CONNECTION, "ネットにつながらない",
                "PCのネット接続・Wi-Fi・プロキシやファイアウォールの設定を確認してください。"),
        BLOCKED(Kind.RESPONSE, "AIが回答を拒否",
                "入力した内容が安全フィルターに引っかかった可能性があります。言い方を変えて試してください。"),
        BAD_RESPONSE(Kind.RESPONSE, "AIの返答が読めない",
                "APIは動いています。たまに起きるので、もう一度試してください。続くならプロンプトを見直してください。"),
        OTHER(Kind.OTHER, "その他のエラー",
                "下の詳細とサーバーのログを確認してください。");

        private final Kind kind;
        private final String label;
        private final String hint;

        Reason(Kind kind, String label, String hint) {
            this.kind = kind;
            this.label = label;
            this.hint = hint;
        }

        public Kind kind() {
            return kind;
        }

        public String label() {
            return label;
        }

        public String hint() {
            return hint;
        }
    }

    private final Reason reason;
    private final String detail;

    /** 応答の中身が使えなかったとき用。原因は {@link Reason#BAD_RESPONSE} になる。 */
    public GeminiException(String message) {
        this(Reason.BAD_RESPONSE, message, null, null);
    }

    /** 応答の中身が使えなかったとき用。原因は {@link Reason#BAD_RESPONSE} になる。 */
    public GeminiException(String message, Throwable cause) {
        this(Reason.BAD_RESPONSE, message, null, cause);
    }

    /**
     * @param detail Google が返したエラー文など、原因を調べる手がかり（無ければ null）
     */
    public GeminiException(Reason reason, String message, String detail, Throwable cause) {
        super(message, cause);
        this.reason = reason;
        this.detail = detail;
    }

    public Reason getReason() {
        return reason;
    }

    public String getDetail() {
        return detail;
    }

    /** 画面に出す1行の説明。例: 「APIが使えない：利用上限に達した」 */
    public String summary() {
        return reason.kind().label() + "：" + reason.label();
    }
}

