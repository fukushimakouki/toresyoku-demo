package com.example.toresyoku.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.example.toresyoku.dto.ChatProfile;
import com.example.toresyoku.service.GeminiException.Kind;
import com.example.toresyoku.service.GeminiException.Reason;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.ObjectMapper;

/**
 * Gemini の失敗を「APIが使えない／通信・混雑／AIの返答」に分けられるか。
 * Gemini の代わりに手元の HTTP サーバーを立てて、決まったエラーを返させる。
 */
class GeminiErrorReasonTest {

    private final ObjectMapper json = new ObjectMapper();
    private final ChatProfile profile =
            new ChatProfile(172, 68.0, 19, "男性", "体を絞りたい", "自宅（自重トレのみ）", "", null);

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    /** 呼ばれた順に status / body を返すサーバー。body が null なら正常な返答を返す。 */
    private String serve(int[] statuses, String[] bodies) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var calls = new AtomicInteger();
        server.createContext("/", exchange -> {
            int i = calls.getAndIncrement();
            String body = bodies[i];
            if (body == null) {
                var ok = json.createObjectNode();
                ok.putArray("candidates").addObject().putObject("content").putArray("parts").addObject()
                        .put("text", "{\"reply\":\"こんにちは。\"}");
                body = json.writeValueAsString(ok);
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(statuses[i], bytes.length);
            try (var output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private GeminiService gemini(String baseUrl, String fallbackModel) {
        return new GeminiService(json, "test-key", "main-model", fallbackModel, baseUrl, false, 1, 1);
    }

    private GeminiException failureOf(GeminiService gemini) {
        try {
            gemini.chatAboutMeals(profile, "こんにちは", false, List.of());
        } catch (GeminiException e) {
            return e;
        }
        throw new AssertionError("失敗するはずが成功した");
    }

    @Test
    void 利用上限の429はAPIが使えないに分けGoogleのエラー文も残す() throws Exception {
        String url = serve(new int[] {429}, new String[] {
                "{\"error\":{\"code\":429,\"message\":\"You exceeded your current quota.\",\"status\":\"RESOURCE_EXHAUSTED\"}}"});
        var gemini = gemini(url, "");

        var e = failureOf(gemini);
        assertThat(e.getReason()).isEqualTo(Reason.QUOTA);
        assertThat(e.getReason().kind()).isEqualTo(Kind.API);
        assertThat(e.getDetail()).isEqualTo("You exceeded your current quota.");
        assertThat(e.summary()).isEqualTo("APIが使えない：利用上限に達した");

        var logged = gemini.callLog().latest();
        assertThat(logged.ok()).isFalse();
        assertThat(logged.reason()).isEqualTo(Reason.QUOTA);
        assertThat(logged.feature()).isEqualTo("食事チャット");
        assertThat(logged.model()).isEqualTo("main-model");
    }

    @Test
    void キーの間違いはAPIが使えないに分ける() throws Exception {
        String url = serve(new int[] {400}, new String[] {
                "{\"error\":{\"code\":400,\"message\":\"API key not valid. Please pass a valid API key.\","
                        + "\"details\":[{\"reason\":\"API_KEY_INVALID\"}]}}"});
        assertThat(failureOf(gemini(url, "")).getReason()).isEqualTo(Reason.KEY_INVALID);
    }

    @Test
    void 前払い残高切れの402は残高切れに分ける() throws Exception {
        String url = serve(new int[] {402}, new String[] {
                "{\"error\":{\"code\":402,\"message\":\"Your prepayment credits are depleted.\","
                        + "\"status\":\"RESOURCE_EXHAUSTED\"}}"});
        var failure = failureOf(gemini(url, ""));
        assertThat(failure.getReason()).isEqualTo(Reason.CREDIT);
        assertThat(failure.getReason().kind()).isEqualTo(GeminiException.Kind.API);
    }

    @Test
    void モデル名の間違いと混雑を見分ける() throws Exception {
        String url = serve(new int[] {404, 503}, new String[] {"{}", "{}"});
        var gemini = gemini(url, "fallback-model");

        assertThat(failureOf(gemini).getReason()).isEqualTo(Reason.OVERLOADED);
        // 本命の失敗（404）も予備の失敗（503）も両方残る。
        var entries = gemini.callLog().recent();
        assertThat(entries).extracting(AiCallLog.Entry::reason)
                .containsExactly(Reason.OVERLOADED, Reason.MODEL_NOT_FOUND);
        assertThat(entries).extracting(AiCallLog.Entry::model)
                .containsExactly("fallback-model", "main-model");
    }

    @Test
    void 本命が混雑でも予備で成功すれば両方の結果が残る() throws Exception {
        String url = serve(new int[] {503, 200}, new String[] {"{}", null});
        var gemini = gemini(url, "fallback-model");

        assertThat(gemini.chatAboutMeals(profile, "こんにちは", false, List.of()).reply()).isEqualTo("こんにちは。");
        var entries = gemini.callLog().recent();
        assertThat(entries.get(0).ok()).isTrue();
        assertThat(entries.get(0).model()).isEqualTo("fallback-model");
        assertThat(entries.get(1).reason()).isEqualTo(Reason.OVERLOADED);
    }

    @Test
    void 返事が遅すぎるときは時間切れに分ける() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try {
                Thread.sleep(2500);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });
        server.start();
        var gemini = gemini("http://127.0.0.1:" + server.getAddress().getPort(), "");

        var e = failureOf(gemini);
        assertThat(e.getReason()).isEqualTo(Reason.TIMEOUT);
        assertThat(e.getReason().kind()).isEqualTo(Kind.CONNECTION);
    }

    @Test
    void つながらないときはネットの問題に分ける() throws Exception {
        int closedPort;
        try (var socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        var e = failureOf(gemini("http://127.0.0.1:" + closedPort, ""));
        assertThat(e.getReason()).isEqualTo(Reason.NETWORK);
        assertThat(e.getDetail()).isNotBlank();
    }

    @Test
    void 返事の中身が読めないときはAIの返答の問題に分ける() throws Exception {
        String url = serve(new int[] {200}, new String[] {
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"JSONではない返事\"}]}}]}"});
        var e = failureOf(gemini(url, ""));
        assertThat(e.getReason()).isEqualTo(Reason.BAD_RESPONSE);
        assertThat(e.getReason().kind()).isEqualTo(Kind.RESPONSE);
    }

    @Test
    void 安全フィルターで止められたときは拒否に分ける() throws Exception {
        String url = serve(new int[] {200}, new String[] {"{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}"});
        assertThat(failureOf(gemini(url, "")).getReason()).isEqualTo(Reason.BLOCKED);
    }

    @Test
    void 接続テストはモデルごとに結果を返す() throws Exception {
        String url = serve(new int[] {200, 429}, new String[] {null, "{}"});
        var results = gemini(url, "fallback-model").checkConnection();

        assertThat(results).extracting(AiCallLog.Entry::model).containsExactly("main-model", "fallback-model");
        assertThat(results.get(0).ok()).isTrue();
        assertThat(results.get(1).reason()).isEqualTo(Reason.QUOTA);
    }

    @Test
    void キーが無いときの接続テストは未設定と分かる() {
        var gemini = new GeminiService(json, "", "main-model", "", "http://127.0.0.1:1", false, 1, 1);
        assertThat(gemini.checkConnection()).singleElement()
                .extracting(AiCallLog.Entry::reason).isEqualTo(Reason.NO_KEY);
    }
}

