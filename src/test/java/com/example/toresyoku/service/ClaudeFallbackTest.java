package com.example.toresyoku.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.example.toresyoku.dto.ChatProfile;
import com.example.toresyoku.service.GeminiException.Reason;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.ObjectMapper;

/**
 * 第3段の Claude。「Gemini 本命 → Gemini 予備 → Claude → 固定メニュー」の順に落ちることと、
 * キーの有無で段が増減すること（設定を書き換えなくても、置いてあるキーで動くこと）を確かめる。
 * Gemini と Claude の代わりに手元の HTTP サーバーを立てる。
 */
class ClaudeFallbackTest {

    private final ObjectMapper json = new ObjectMapper();
    private final ChatProfile profile =
            new ChatProfile(172, 68.0, 19, "男性", "体を絞りたい", "ジムに通える", "", null);
    private HttpServer geminiServer;
    private HttpServer claudeServer;

    @AfterEach
    void stopServers() {
        if (geminiServer != null) {
            geminiServer.stop(0);
        }
        if (claudeServer != null) {
            claudeServer.stop(0);
        }
    }

    /** 指定したステータスと本文を返し続ける Gemini。呼ばれた回数を数える。 */
    private String geminiFailing(int status, String errorBody, AtomicInteger calls) throws IOException {
        geminiServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        geminiServer.createContext("/", exchange -> {
            calls.incrementAndGet();
            byte[] bytes = errorBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (var output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
        geminiServer.start();
        return "http://127.0.0.1:" + geminiServer.getAddress().getPort();
    }

    /** 前払い残高切れ（402）を返し続ける Gemini。呼ばれた回数を数える。 */
    private String geminiOutOfCredit(AtomicInteger calls) throws IOException {
        return geminiFailing(402, "{\"error\":{\"code\":402,\"message\":\"Your prepayment credits are depleted.\"}}", calls);
    }

    /** Claude の Messages API の形で、決まった本文（status が 200 以外ならエラー本文）を返す。 */
    private String claudeReplying(int status, String bodyOrText) throws IOException {
        claudeServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        claudeServer.createContext("/", exchange -> {
            String body;
            if (status == 200) {
                var message = json.createObjectNode()
                        .put("id", "msg_test").put("type", "message").put("role", "assistant")
                        .put("model", "claude-haiku-5-5").put("stop_reason", "end_turn");
                message.putNull("stop_sequence");
                message.putArray("content").addObject().put("type", "text").put("text", bodyOrText);
                message.putObject("usage").put("input_tokens", 10).put("output_tokens", 5);
                body = json.writeValueAsString(message);
            } else {
                body = bodyOrText;
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (var output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
        claudeServer.start();
        return "http://127.0.0.1:" + claudeServer.getAddress().getPort();
    }

    private GeminiService service(String geminiKey, String geminiUrl, ClaudeClient claude) {
        return new GeminiService(json, geminiKey, "main-model", "fallback-model",
                geminiUrl == null ? "http://127.0.0.1:1" : geminiUrl, false, 2, 5, claude);
    }

    private ClaudeClient claude(String key, String url) {
        return new ClaudeClient(key, "claude-haiku-5-5", url, 5);
    }

    @Test
    void Geminiが混雑で両方失敗したらClaudeで答える() throws Exception {
        var geminiCalls = new AtomicInteger();
        var gemini = service("gemini-key",
                geminiFailing(503, "{\"error\":{\"code\":503,\"message\":\"overloaded\"}}", geminiCalls),
                claude("claude-key", claudeReplying(200, "{\"reply\":\"Claudeです。\"}")));

        var reply = gemini.chatAboutMeals(profile, "こんにちは", false, List.of());

        assertThat(reply.reply()).isEqualTo("Claudeです。");
        assertThat(geminiCalls).hasValue(2);
        // 新しい順: Claude の成功、予備の混雑、本命の混雑。
        assertThat(gemini.callLog().recent())
                .extracting(AiCallLog.Entry::model)
                .containsExactly("claude-haiku-5-5", "fallback-model", "main-model");
        assertThat(gemini.callLog().recent().get(1).reason()).isEqualTo(Reason.OVERLOADED);
    }

    @Test
    void 残高切れやキー無効は予備Geminiを飛ばして即Claudeへ切り替える() throws Exception {
        var geminiCalls = new AtomicInteger();
        var gemini = service("gemini-key", geminiOutOfCredit(geminiCalls),
                claude("claude-key", claudeReplying(200, "{\"reply\":\"Claudeです。\"}")));

        var reply = gemini.chatAboutMeals(profile, "こんにちは", false, List.of());

        assertThat(reply.reply()).isEqualTo("Claudeです。");
        assertThat(geminiCalls).hasValue(1);
        // 予備モデルは飛ばされ、本命の残高切れ → Claude の成功になる。
        assertThat(gemini.callLog().recent())
                .extracting(AiCallLog.Entry::model)
                .containsExactly("claude-haiku-5-5", "main-model");
        assertThat(gemini.callLog().recent().get(1).reason()).isEqualTo(Reason.CREDIT);
    }

    @Test
    void Claudeのキーだけあれば_Claudeだけで動く() throws Exception {
        var gemini = service("", null, claude("claude-key", claudeReplying(200, "{\"reply\":\"Claudeです。\"}")));

        assertThat(gemini.isUsingMock()).isFalse();
        assertThat(gemini.chatAboutMeals(profile, "こんにちは", false, List.of()).reply()).isEqualTo("Claudeです。");
        assertThat(gemini.callLog().recent()).hasSize(1);
        assertThat(gemini.settings().claudeKeySet()).isTrue();
        assertThat(gemini.settings().apiKeySet()).isFalse();
    }

    @Test
    void Claudeのキーが無ければ今までどおり() throws Exception {
        var geminiCalls = new AtomicInteger();
        var gemini = service("gemini-key", geminiOutOfCredit(geminiCalls), claude("", "http://127.0.0.1:1"));

        assertThatThrownBy(() -> gemini.chatAboutMeals(profile, "こんにちは", false, List.of()))
                .isInstanceOf(GeminiException.class)
                .extracting(e -> ((GeminiException) e).getReason()).isEqualTo(Reason.CREDIT);
        assertThat(geminiCalls).hasValue(1);
        assertThat(gemini.settings().claudeKeySet()).isFalse();

        // どちらのキーも無ければモック（固定メニュー）のまま。
        assertThat(service("", null, claude("", "http://127.0.0.1:1")).isUsingMock()).isTrue();
    }

    @Test
    void Claudeの残高不足も残高切れに分ける() throws Exception {
        var gemini = service("", null, claude("claude-key", claudeReplying(400,
                "{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\","
                        + "\"message\":\"Your credit balance is too low to access the Anthropic API.\"}}")));

        assertThatThrownBy(() -> gemini.chatAboutMeals(profile, "こんにちは", false, List.of()))
                .isInstanceOf(GeminiException.class)
                .extracting(e -> ((GeminiException) e).getReason()).isEqualTo(Reason.CREDIT);
    }

    @Test
    void Claudeのエラーを原因に分ける() {
        assertThat(ClaudeClient.reasonOf(401, "")).isEqualTo(Reason.KEY_INVALID);
        assertThat(ClaudeClient.reasonOf(404, "")).isEqualTo(Reason.MODEL_NOT_FOUND);
        assertThat(ClaudeClient.reasonOf(429, "")).isEqualTo(Reason.QUOTA);
        assertThat(ClaudeClient.reasonOf(529, "")).isEqualTo(Reason.OVERLOADED);
        assertThat(ClaudeClient.reasonOf(400, "Your credit balance is too low")).isEqualTo(Reason.CREDIT);
    }
}

