package com.example.toresyoku.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.example.toresyoku.dto.ChatProfile;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.ObjectMapper;

/**
 * 普通の相談（メニュー作成ではない）でも、AI が具体的な献立・運動を出したら返す（参考動画を探すため）。
 * Gemini の代わりに手元の HTTP サーバーを立てて、決まった返答を返させる。
 */
class GeminiChatMenuTest {

    private final ObjectMapper json = new ObjectMapper();
    private final ChatProfile profile =
            new ChatProfile(172, 68.0, 19, "男性", "体を絞りたい", "自宅（自重トレのみ）", "", null);

    private GeminiService geminiReplying(HttpServer server, String... replies) throws IOException {
        var calls = new AtomicInteger();
        server.createContext("/", exchange -> {
            var response = json.createObjectNode();
            response.putArray("candidates").addObject().putObject("content").putArray("parts").addObject()
                    .put("text", replies[calls.getAndIncrement()]);
            byte[] bytes = json.writeValueAsString(response).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (var output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
        server.start();
        return new GeminiService(json, "test-key", "test-model", "",
                "http://127.0.0.1:" + server.getAddress().getPort(), false, 2, 5);
    }

    @Test
    void 普通の相談で出した献立と運動も返す() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            var gemini = geminiReplying(server,
                    "{\"reply\":\"おすすめの夕食です。\",\"meal\":{\"dinner\":\"鶏むね肉のソテー\"}}",
                    "{\"reply\":\"おすすめの運動です。\",\"training\":[{\"name\":\"スクワット\",\"sets\":\"10回\",\"note\":\"ゆっくり\"}]}",
                    "{\"reply\":\"こんにちは。\",\"meal\":{\"breakfast\":null,\"lunch\":\"\",\"dinner\":null}}",
                    "{\"reply\":\"休みましょう。\",\"training\":[]}");

            var meal = gemini.chatAboutMeals(profile, "夕食を提案して", false, List.of());
            assertThat(meal.meal().dinner()).isEqualTo("鶏むね肉のソテー");
            assertThat(meal.meal().breakfast()).isNull();

            var workout = gemini.chatAboutWorkouts(profile, "スクワットを教えて", false, List.of());
            assertThat(workout.training()).hasSize(1);
            assertThat(workout.training().getFirst().name()).isEqualTo("スクワット");

            // 中身の無い献立・空の運動は「出していない」として null にする。
            assertThat(gemini.chatAboutMeals(profile, "こんにちは", false, List.of()).meal()).isNull();
            assertThat(gemini.chatAboutWorkouts(profile, "疲れた", false, List.of()).training()).isNull();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void 記録依頼の食事と運動を構造化して返す() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            String today = LocalDate.now().toString();
            var gemini = geminiReplying(server,
                    "{\"reply\":\"昼食を記録しました。\",\"records\":[{\"date\":\"" + today
                            + "\",\"name\":\"おにぎり2個\",\"calories\":360,\"mealType\":\"昼食\"}]}",
                    "{\"reply\":\"運動を記録しました。\",\"records\":[{\"date\":\"" + today
                            + "\",\"name\":\"ジョギング30分\",\"calories\":240,\"mealType\":null}]}");

            var meal = gemini.chatAboutMeals(profile, "昼食を記録して", false, List.of());
            assertThat(meal.recorded()).hasSize(1);
            assertThat(meal.recorded().getFirst().name()).isEqualTo("おにぎり2個");
            assertThat(meal.recorded().getFirst().mealType()).isEqualTo("昼食");

            var workout = gemini.chatAboutWorkouts(profile, "ジョギングを記録して", false, List.of());
            assertThat(workout.recorded()).hasSize(1);
            assertThat(workout.recorded().getFirst().calories()).isEqualTo(240);
            assertThat(workout.recorded().getFirst().mealType()).isNull();
        } finally {
            server.stop(0);
        }
    }
}

