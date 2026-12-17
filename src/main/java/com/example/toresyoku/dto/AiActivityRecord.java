package com.example.toresyoku.dto;

import java.time.LocalDate;

/**
 * AIチャットがユーザーの依頼に応じて追加する食事・運動記録。
 *
 * @param date 記録日
 * @param name 食事内容、または運動内容（量・時間も分かれば含める）
 * @param calories 食事の摂取、または運動の消費カロリー
 * @param mealType 食事だけ。朝食 / 昼食 / 夕食 / 間食。運動では null
 */
public record AiActivityRecord(
        LocalDate date,
        String name,
        int calories,
        String mealType) {
}

