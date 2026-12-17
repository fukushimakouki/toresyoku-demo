package com.example.toresyoku.dto;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 会員登録フォームの受け皿。 */
public class SignupForm {

    @NotBlank(message = "ログインIDを入力してください")
    @Size(min = 3, max = 50, message = "ログインIDは3〜50文字で入力してください")
    @Pattern(regexp = "[a-zA-Z0-9_]*", message = "ログインIDは半角英数字と _ だけが使えます")
    private String loginId = "";

    @Size(max = 50, message = "表示名は50文字以内で入力してください")
    private String displayName = "";

    // BCrypt の上限はUTF-8で72バイト。文字数に加え、Controllerでもバイト数を検証する。
    @NotBlank(message = "パスワードを入力してください")
    @Size(min = 8, max = 72, message = "パスワードは8〜72文字で入力してください")
    private String password = "";

    @NotBlank(message = "確認用パスワードを入力してください")
    private String passwordConfirm = "";

    @NotNull(message = "年齢を入力してください")
    @Min(value = 15, message = "年齢は15〜90歳で入力してください")
    @Max(value = 90, message = "年齢は15〜90歳で入力してください")
    private Integer age;

    @NotNull(message = "身長を入力してください")
    @Min(value = 100, message = "身長は100〜250cmで入力してください")
    @Max(value = 250, message = "身長は100〜250cmで入力してください")
    private Integer heightCm;

    @NotBlank(message = "性別を選択してください")
    @Pattern(regexp = "男性|女性|回答しない", message = "性別を選択肢から選択してください")
    private String gender = "";

    @NotBlank(message = "普段の過ごし方を選択してください")
    @Pattern(regexp = "座って過ごすことが多い|通学・買い物などで歩く|立ち仕事や体を動かす仕事が多い",
            message = "普段の過ごし方を選択肢から選択してください")
    private String activityLevel = "";

    @NotBlank(message = "運動環境を選択してください")
    @Pattern(regexp = "自宅（自重トレのみ）|自宅（ダンベルあり）|ジムに通える|外を走れる",
            message = "運動環境を選択肢から選択してください")
    private String environment = "";

    @Size(max = 200, message = "アレルギー・苦手な食べ物は200文字以内で入力してください")
    private String allergy = "";

    @Pattern(regexp = "|体を絞りたい|筋肉をつけたい|体重を増やしたい|健康を維持したい",
            message = "体づくりの目標を選択肢から選択してください")
    private String goal = "";

    @DecimalMin(value = "30.0", message = "目標体重は30〜200kgで入力してください")
    @DecimalMax(value = "200.0", message = "目標体重は30〜200kgで入力してください")
    @Digits(integer = 3, fraction = 1, message = "目標体重は小数第1位までで入力してください")
    private Double targetWeightKg;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate targetDate;

    @Min(value = 500, message = "1日の目標カロリーは500〜10000kcalで入力してください")
    @Max(value = 10000, message = "1日の目標カロリーは500〜10000kcalで入力してください")
    private Integer targetCalories;

    /** 確認用と一致しているか。Controller で照合する。 */
    public boolean passwordMatches() {
        return password != null && password.equals(passwordConfirm);
    }

    public String getLoginId() {
        return loginId;
    }

    public void setLoginId(String loginId) {
        this.loginId = loginId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getPasswordConfirm() {
        return passwordConfirm;
    }

    public void setPasswordConfirm(String passwordConfirm) {
        this.passwordConfirm = passwordConfirm;
    }

    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }
    public Integer getHeightCm() { return heightCm; }
    public void setHeightCm(Integer heightCm) { this.heightCm = heightCm; }
    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }
    public String getActivityLevel() { return activityLevel; }
    public void setActivityLevel(String activityLevel) { this.activityLevel = activityLevel; }
    public String getEnvironment() { return environment; }
    public void setEnvironment(String environment) { this.environment = environment; }
    public String getAllergy() { return allergy; }
    public void setAllergy(String allergy) { this.allergy = allergy; }
    public String getGoal() { return goal; }
    public void setGoal(String goal) { this.goal = goal == null ? "" : goal; }
    public Double getTargetWeightKg() { return targetWeightKg; }
    public void setTargetWeightKg(Double targetWeightKg) { this.targetWeightKg = targetWeightKg; }
    public LocalDate getTargetDate() { return targetDate; }
    public void setTargetDate(LocalDate targetDate) { this.targetDate = targetDate; }
    public Integer getTargetCalories() { return targetCalories; }
    public void setTargetCalories(Integer targetCalories) { this.targetCalories = targetCalories; }
}

