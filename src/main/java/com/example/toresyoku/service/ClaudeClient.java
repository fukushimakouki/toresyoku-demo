package com.example.toresyoku.service;

import java.io.InterruptedIOException;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.example.toresyoku.service.GeminiException.Reason;

/**
 * Claude（Anthropic）を呼ぶ。{@link GeminiService} のフォールバック連鎖の第3段で、キーがある人だけ使う。
 *
 * <p>順番は「Gemini 本命 → Gemini 予備 → Claude → 固定メニュー」。Gemini が動く人の挙動は変わらない。
 * キーは {@code anthropic.api-key}（secrets.properties）か環境変数 {@code ANTHROPIC_API_KEY} から読む。
 * どちらも無ければ {@link #available()} が false になり、この段は飛ばされる。
 *
 * <p>失敗は Gemini と同じ {@link GeminiException} の {@link Reason} に分けるので、/ai-status の見方も同じ。
 */
@Component
public class ClaudeClient {

    private static final Logger log = LoggerFactory.getLogger(ClaudeClient.class);

    /** 思考の分も含めた上限。返答 JSON は 3000 文字以内なので、これで足りる。 */
    private static final long MAX_TOKENS = 8000L;

    private final String model;
    private final AnthropicClient client;

    public ClaudeClient(
            @Value("${anthropic.api-key:}") String apiKey,
            @Value("${anthropic.model:claude-haiku-5-5}") String model,
            @Value("${anthropic.base-url:https://api.anthropic.com}") String baseUrl,
            @Value("${gemini.read-timeout-seconds:45}") int timeoutSeconds) {
        this.model = model;
        String key = apiKey == null ? "" : apiKey.trim();
        // キーが無いときはクライアントを作らない（作ると SDK が環境から別の認証を探しにいくため）。
        this.client = key.isEmpty() ? null
                : AnthropicOkHttpClient.builder()
                        .apiKey(key)
                        .baseUrl(baseUrl)
                        .timeout(Duration.ofSeconds(timeoutSeconds))
                        // 再試行は連鎖側（固定メニューへ落とす）に任せる。SDK に任せると時間切れが3倍に延びる。
                        .maxRetries(0)
                        .build();
    }

    /** キーがあり、使えるか。 */
    public boolean available() {
        return client != null;
    }

    public String model() {
        return model;
    }

    /**
     * プロンプトを1回送り、返答の本文（JSON の文字列のはず）を返す。
     *
     * @throws GeminiException 呼び出しに失敗したとき。原因は Gemini と同じ分類
     */
    public String complete(String prompt) {
        if (client == null) {
            throw new GeminiException(Reason.NO_KEY, "Claude のAPIキーが設定されていません", null, null);
        }
        Message response;
        try {
            response = client.messages().create(MessageCreateParams.builder()
                    .model(model)
                    .maxTokens(MAX_TOKENS)
                    // 相談チャットは速さが大事。考える量を一番少なくして 25 秒の時間切れに収める。
                    .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
                    .addUserMessage(prompt)
                    .build());
        } catch (AnthropicServiceException e) {
            String body = String.valueOf(e.body());
            log.error("Claude がエラー応答を返しました model={} status={} body={}", model, e.statusCode(), body);
            throw new GeminiException(reasonOf(e.statusCode(), body),
                    "Claude がエラーを返しました (HTTP " + e.statusCode() + ")", e.getMessage(), e);
        } catch (AnthropicIoException e) {
            log.error("Claude への接続に失敗しました model={}", model, e);
            throw new GeminiException(isTimeout(e) ? Reason.TIMEOUT : Reason.NETWORK,
                    "Claude へ接続できませんでした", String.valueOf(e.getMessage()), e);
        }

        StopReason stop = response.stopReason().orElse(null);
        if (StopReason.REFUSAL.equals(stop)) {
            throw new GeminiException(Reason.BLOCKED, "Claude が応答を拒否しました", null, null);
        }
        var text = new StringBuilder();
        response.content().forEach(block -> block.text().ifPresent(t -> text.append(t.text())));
        if (text.isEmpty()) {
            throw new GeminiException(Reason.BAD_RESPONSE,
                    "Claude の応答に本文が含まれていません (stop_reason=" + stop + ")", null, null);
        }
        if (StopReason.MAX_TOKENS.equals(stop)) {
            throw new GeminiException(Reason.BAD_RESPONSE, "Claude の応答が途中で切れました (max_tokens)", null, null);
        }
        return text.toString();
    }

    /** Claude が返した HTTP エラーを、Gemini と同じ原因に分ける。 */
    static Reason reasonOf(int status, String body) {
        String text = body == null ? "" : body;
        // 残高不足は 400 で「credit balance is too low」と返る。
        if (text.contains("credit balance")) {
            return Reason.CREDIT;
        }
        return switch (status) {
            case 401, 403 -> Reason.KEY_INVALID;
            case 404 -> Reason.MODEL_NOT_FOUND;
            case 429 -> Reason.QUOTA;
            default -> status >= 500 ? Reason.OVERLOADED : Reason.OTHER;
        };
    }

    private static boolean isTimeout(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof InterruptedIOException) {
                return true;
            }
        }
        return false;
    }
}

