package com.example.toresyoku.service;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Gemini を呼んだ結果を新しい順に少しだけ覚えておく。/ai-status の画面で見るためのもの。
 *
 * <p>メモリに持つだけなので、アプリを再起動すると消える。相談の中身は入れない
 * （全ユーザーが見る画面に出すため）。
 */
public class AiCallLog {

    static final int MAX_ENTRIES = 20;

    /**
     * 1回分の呼び出し結果。
     *
     * @param feature 何のために呼んだか（提案・食事チャットなど）
     * @param reason  成功なら null
     * @param message 失敗の説明（成功なら null）
     * @param detail  Google が返したエラー文など（無ければ null）
     */
    public record Entry(LocalDateTime at, String feature, String model,
            GeminiException.Reason reason, String message, String detail) {

        public boolean ok() {
            return reason == null;
        }
    }

    private final Deque<Entry> entries = new ArrayDeque<>();

    public synchronized Entry success(String feature, String model) {
        return add(new Entry(LocalDateTime.now(), feature, model, null, null, null));
    }

    public synchronized Entry failure(String feature, String model, GeminiException e) {
        return add(new Entry(LocalDateTime.now(), feature, model, e.getReason(), e.getMessage(), e.getDetail()));
    }

    /** 新しい順。 */
    public synchronized List<Entry> recent() {
        return List.copyOf(entries);
    }

    /** いちばん新しい結果。まだ1回も呼んでいなければ null。 */
    public synchronized Entry latest() {
        return entries.peekFirst();
    }

    private Entry add(Entry entry) {
        entries.addFirst(entry);
        while (entries.size() > MAX_ENTRIES) {
            entries.removeLast();
        }
        return entry;
    }
}

