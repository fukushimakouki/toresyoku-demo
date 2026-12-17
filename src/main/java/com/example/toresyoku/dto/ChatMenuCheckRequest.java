package com.example.toresyoku.dto;

import java.util.List;
import java.util.Map;

/**
 * チャット提案メニューの実施チェック保存リクエスト。
 *
 * @param doneKeys   チェックが付いた項目のキー（meal: breakfast/lunch/dinner、workout: 0/1/2...）。
 *                   空リストは「すべてできなかった」として記録する。
 * @param actualSets 運動項目ごとの実績セット数（キー → セット数）。食事や未指定は空マップ可。
 */
public record ChatMenuCheckRequest(List<String> doneKeys, Map<String, Integer> actualSets) {

    public ChatMenuCheckRequest {
        doneKeys = doneKeys == null ? List.of() : List.copyOf(doneKeys);
        actualSets = actualSets == null ? Map.of() : Map.copyOf(actualSets);
    }

    public ChatMenuCheckRequest(List<String> doneKeys) {
        this(doneKeys, Map.of());
    }
}

