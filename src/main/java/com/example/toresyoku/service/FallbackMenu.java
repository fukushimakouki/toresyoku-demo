package com.example.toresyoku.service;

import java.util.List;

import com.example.toresyoku.dto.SuggestionResponse;

/**
 * モックモード（APIキー未設定や gemini.mock=true）のときにチャットで返すサンプルメニュー。
 */
final class FallbackMenu {

    private FallbackMenu() {
    }

    /** 運動の3種目。ダッシュボードのチャットのサンプル表示で使う。 */
    static List<SuggestionResponse.Training> training() {
        return List.of(
                new SuggestionResponse.Training("スクワット", "15回 × 3セット",
                        "太ももとお尻。膝がつま先より前に出ないところまで下ろす", 3, 15),
                new SuggestionResponse.Training("膝つき腕立て伏せ", "10回 × 3セット",
                        "きつければ壁に手をついて角度を浅くする", 3, 10),
                new SuggestionResponse.Training("プランク", "30秒 × 3セット",
                        "腰が落ちないように。疲れているなら20秒でよい", 3, 8));
    }

    /** 朝・昼・夕の食事。ダッシュボードのチャットのサンプル表示で使う。 */
    static SuggestionResponse.Meal meal() {
        return new SuggestionResponse.Meal(
                "ごはん1杯・納豆・ゆで卵1個・味噌汁",
                "学食の定食（主菜は焼き魚か鶏肉）＋ごはん小盛り＋サラダ",
                "鶏むね肉のソテー・ブロッコリー・ごはん1杯",
                480, 650, 580);
    }
}

