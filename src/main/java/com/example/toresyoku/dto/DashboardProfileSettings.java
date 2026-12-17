package com.example.toresyoku.dto;

import java.time.LocalDate;

import com.example.toresyoku.entity.Profile;
import com.example.toresyoku.entity.User;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 登録時の情報と、ダッシュボードで編集する目標。認証情報は含めない。 */
public record DashboardProfileSettings(
        @NotBlank @Size(max = 50) String displayName,
        @NotNull @Min(15) @Max(90) Integer age,
        @NotBlank @Pattern(regexp = "男性|女性|回答しない") String gender,
        @NotNull @Min(100) @Max(250) Integer heightCm,
        @Pattern(regexp = "(体を絞りたい|筋肉をつけたい|体重を増やしたい|健康を維持したい)?") String goal,
        @NotBlank @Pattern(regexp = "自宅（自重トレのみ）|自宅（ダンベルあり）|ジムに通える|外を走れる") String environment,
        @Size(max = 200) String allergy,
        @DecimalMin("30.0") @DecimalMax("200.0") @Digits(integer = 3, fraction = 1) Double targetWeightKg,
        LocalDate targetDate,
        @Min(500) @Max(10000) Integer targetCalories,
        @Pattern(regexp = "座って過ごすことが多い|通学・買い物などで歩く|立ち仕事や体を動かす仕事が多い",
                message = "普段の過ごし方を選択してください") String activityLevel) {

    public DashboardProfileSettings {
        goal = goal == null ? "" : goal;
    }

    public static DashboardProfileSettings of(User user, Profile profile) {
        return new DashboardProfileSettings(user.getDisplayName(), profile.getAge(), profile.getGender(),
                profile.getHeightCm(), profile.getGoal(), profile.getEnvironment(), profile.getAllergy(),
                profile.getTargetWeightKg(), profile.getTargetDate(), profile.getTargetCalories(),
                profile.getActivityLevel());
    }
}

