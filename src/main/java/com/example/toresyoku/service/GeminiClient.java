package com.example.toresyoku.service;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.example.toresyoku.service.GeminiException.Reason;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Gemini API との HTTP 通信・応答本文の取り出し・エラー分類を担うクライアント。
 * {@link ClaudeClient} と対になる層で、プロンプト作成やアプリ固有の JSON 解釈は持たない。
 */
final class GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

    /** 本文が空のとき、この finishReason なら「拒否された」とみなす。 */
    private static final Set<String> BLOCKED_FINISH_REASONS =
            Set.of("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII");

    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final String apiKey;

    GeminiClient(ObjectMapper objectMapper, String apiKey, String baseUrl,
            int connectTimeoutSeconds, int readTimeoutSeconds) {
        this.objectMapper = objectMapper;
        this.apiKey = apiKey == null ? "" : apiKey.trim();

        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(connectTimeoutSeconds));
        factory.setReadTimeout(Duration.ofSeconds(readTimeoutSeconds));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    /** API キーが設定されているか。 */
    boolean hasApiKey() {
        return StringUtils.hasText(apiKey);
    }

    /** Gemini を呼び、応答本文（JSON の文字列）を取り出す。 */
    String generateJson(String prompt, String targetModel) {
        if (!hasApiKey()) {
            throw new GeminiException(Reason.NO_KEY, "APIキーが設定されていません", null, null);
        }
        var body = objectMapper.createObjectNode();
        var parts = body.putArray("contents").addObject().putArray("parts");
        parts.addObject().put("text", prompt);
        body.putObject("generationConfig")
                .put("responseMimeType", "application/json")
                .put("temperature", 0.7);

        String raw = postRequest(targetModel, body);
        if (!StringUtils.hasText(raw)) {
            throw new GeminiException("Gemini から空の応答が返りました");
        }
        return extractText(raw);
    }

    private String postRequest(String targetModel, Object body) {
        try {
            // 応答を String ではなく byte[] で受けて自分で UTF-8 として読む。
            // Gemini はまれに Content-Type: application/octet-stream で返してくることがあり、
            // String で受けると変換できずに失敗扱いになっていたため。
            byte[] rawBytes = restClient.post()
                    .uri("/v1beta/models/{model}:generateContent", targetModel)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(byte[].class);
            return rawBytes == null ? "" : new String(rawBytes, StandardCharsets.UTF_8);
        } catch (RestClientResponseException e) {
            String errorBody = e.getResponseBodyAsString();
            int status = e.getStatusCode().value();
            log.error("Gemini がエラー応答を返しました model={} status={} body={}",
                    targetModel, status, abbreviate(errorBody));
            throw new GeminiException(reasonOf(status, errorBody),
                    "Gemini がエラーを返しました (HTTP " + status + ")", googleMessage(errorBody), e);
        } catch (RestClientException e) {
            log.error("Gemini への接続に失敗しました model={}", targetModel, e);
            throw new GeminiException(reasonOf(e),
                    "Gemini へ接続できませんでした", rootCauseText(e), e);
        }
    }

    private String extractText(String raw) {
        try {
            JsonNode root = objectMapper.readTree(raw);
            JsonNode candidate = root.path("candidates").path(0);
            if (candidate.isMissingNode()) {
                String reason = root.path("promptFeedback").path("blockReason").asText("");
                throw StringUtils.hasText(reason)
                        ? new GeminiException(Reason.BLOCKED, "Gemini が応答を拒否しました (" + reason + ")", null, null)
                        : new GeminiException("Gemini の応答に候補が含まれていません");
            }
            var text = new StringBuilder();
            for (JsonNode part : candidate.path("content").path("parts")) {
                text.append(part.path("text").asText(""));
            }
            if (text.isEmpty()) {
                String finishReason = candidate.path("finishReason").asText("不明");
                throw new GeminiException(
                        BLOCKED_FINISH_REASONS.contains(finishReason) ? Reason.BLOCKED : Reason.BAD_RESPONSE,
                        "Gemini の応答に本文が含まれていません (finishReason=" + finishReason + ")", null, null);
            }
            return text.toString();
        } catch (GeminiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Gemini の応答を解釈できませんでした raw={}", abbreviate(raw), e);
            throw new GeminiException("Gemini の応答を解釈できませんでした", e);
        }
    }

    /** Gemini が返した HTTP エラーを原因に分ける。 */
    static Reason reasonOf(int status, String body) {
        String text = body == null ? "" : body;
        if (status == 429) {
            return Reason.QUOTA;
        }
        // 前払い（Prepay）の残高が0になると、その課金アカウントの全キーが 402 を返す。
        if (status == 402) {
            return Reason.CREDIT;
        }
        if (status == 404) {
            return Reason.MODEL_NOT_FOUND;
        }
        // キーの間違いは 400（API_KEY_INVALID）、無効化・権限なしは 401 / 403 で返る。
        if (status == 401 || status == 403
                || (status == 400 && (text.contains("API_KEY_INVALID") || text.contains("API key")))) {
            return Reason.KEY_INVALID;
        }
        if (status >= 500) {
            return Reason.OVERLOADED;
        }
        return Reason.OTHER;
    }

    /** 応答が返る前に失敗したもの（ネット・時間切れ）を原因に分ける。 */
    static Reason reasonOf(RestClientException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SocketTimeoutException timeout) {
                String message = timeout.getMessage() == null ? "" : timeout.getMessage().toLowerCase();
                return message.contains("connect") ? Reason.NETWORK : Reason.TIMEOUT;
            }
        }
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof IOException) {
                return Reason.NETWORK;
            }
        }
        return Reason.OTHER;
    }

    /** Google のエラー応答（{"error":{"message":...}}）から説明文を取り出す。 */
    private String googleMessage(String body) {
        if (!StringUtils.hasText(body)) {
            return null;
        }
        try {
            String message = objectMapper.readTree(body).path("error").path("message").asText("");
            if (StringUtils.hasText(message)) {
                return abbreviate(message);
            }
        } catch (Exception ignored) {
            // JSON でなければ本文をそのまま使う
        }
        return abbreviate(body);
    }

    private static String rootCauseText(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getClass().getSimpleName()
                + (root.getMessage() == null ? "" : ": " + abbreviate(root.getMessage()));
    }

    static String abbreviate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() <= 500 ? s : s.substring(0, 500) + "...(略)";
    }
}

