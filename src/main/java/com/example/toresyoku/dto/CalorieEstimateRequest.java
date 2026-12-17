package com.example.toresyoku.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * ダッシュボードの「AIでカロリーを調べる」から届くJSON。1件ずつ送られてくる。
 *
 * @param type        meal（摂取）か workout（消費）
 * @param description 食べたもの・量、または運動・時間・回数
 * @param weightKg    運動のときだけ。消費カロリーの推定に使う。空なら null
 */
public record CalorieEstimateRequest(
        @NotBlank @Pattern(regexp = "meal|workout") String type,
        @NotBlank @Size(max = 1000) String description,
        @DecimalMin("30.0") @DecimalMax("200.0") Double weightKg) {
}

