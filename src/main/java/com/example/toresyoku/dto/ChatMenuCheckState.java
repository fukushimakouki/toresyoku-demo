package com.example.toresyoku.dto;

import java.util.List;
import java.util.Map;

/**
 * 1つのチャット提案（{@code chat_exchange}）に対する実施チェック状態。
 *
 * @param recorded   一度でも保存済みか
 * @param doneKeys   チェック済みの項目キー一覧
 * @param doneCount  実施できた項目数
 * @param totalCount 対象となる全項目数
 * @param percent    達成率（0〜100、四捨五入）。totalCount が 0 なら 0
 * @param actualSets 運動項目ごとの保存済み実績セット数（キー → セット数）
 */
public record ChatMenuCheckState(
        boolean recorded,
        List<String> doneKeys,
        int doneCount,
        int totalCount,
        int percent,
        Map<String, Integer> actualSets) {

    public static final ChatMenuCheckState UNRECORDED = new ChatMenuCheckState(false, List.of(), 0, 0, 0, Map.of());

    public ChatMenuCheckState {
        doneKeys = doneKeys == null ? List.of() : List.copyOf(doneKeys);
        actualSets = actualSets == null ? Map.of() : Map.copyOf(actualSets);
    }

    public static ChatMenuCheckState of(boolean recorded, List<String> doneKeys, int doneCount, int totalCount) {
        return of(recorded, doneKeys, doneCount, totalCount, Map.of());
    }

    public static ChatMenuCheckState of(
            boolean recorded, List<String> doneKeys, int doneCount, int totalCount, Map<String, Integer> actualSets) {
        int pct = totalCount <= 0 ? 0 : (int) Math.round(doneCount * 100.0 / totalCount);
        return new ChatMenuCheckState(recorded, doneKeys, doneCount, totalCount, pct, actualSets);
    }
}

