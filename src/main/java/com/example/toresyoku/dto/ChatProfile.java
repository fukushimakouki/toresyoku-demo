package com.example.toresyoku.dto;

import com.example.toresyoku.entity.Profile;

/**
 * ダッシュボードのチャットで AI に渡すプロフィール。JSON にしてプロンプトへ埋める。
 *
 * <p>画面から送らせず、サーバー側でログイン中のユーザーの DB から組み立てる。
 * 画面の値を信じると、他人になりすましたプロフィールや不正な値を混ぜられるため。
 *
 * @param weightKg 一番新しい体重の記録。まだ無ければ null
 */
public record ChatProfile(
        Integer heightCm,
        Double weightKg,
        Integer age,
        String gender,
        String goal,
        String environment,
        String allergy,
        Double targetWeightKg) {

    public static ChatProfile of(Profile profile, Double latestWeightKg) {
        return new ChatProfile(
                profile.getHeightCm(),
                latestWeightKg,
                profile.getAge(),
                profile.getGender(),
                profile.getGoal(),
                profile.getEnvironment(),
                profile.getAllergy(),
                profile.getTargetWeightKg());
    }
}

