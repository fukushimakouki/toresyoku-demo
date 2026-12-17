package com.example.toresyoku.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * ダッシュボードの食事・運動チャットから届くJSON。
 *
 * <p>プロフィールと会話の履歴はここに含めない（どちらもサーバー側で DB から組み立てる。
 * {@link ChatProfile} / {@code ChatHistoryService}）。画面の値は書き換えられるため。
 *
 * @param generateMenu true なら「今日のおすすめメニューを決めてもらう」ボタン
 */
public record ChatRequest(
        @NotBlank @Size(max = 1100) String message,
        boolean generateMenu) {

    /** AI に渡す会話の1発言。role は user（相談）か assistant（AI の返答）。 */
    public record Message(String role, String text) {
    }
}

