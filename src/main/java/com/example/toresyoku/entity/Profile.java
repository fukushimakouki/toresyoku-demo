package com.example.toresyoku.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * `profile` テーブルの1行。ユーザー1人につき1件。
 *
 * <p>体重は入れない。日々変わる値なので `weight_log`（工程4）に一本化し、
 * ここには変わりにくい項目だけを置く。
 */
public class Profile {

    private Long userId;
    private Integer heightCm;
    private Integer age;
    private String gender;
    private String goal;
    private String environment;
    /** 普段の過ごし方。未選択なら null。 */
    private String activityLevel;
    private String allergy;
    /** 目標体重。未設定なら null。DB は DECIMAL(4,1)。 */
    private Double targetWeightKg;
    /** 目標日。未設定なら null。 */
    private LocalDate targetDate;
    /** 1日の目標摂取カロリー。未設定なら null。 */
    private Integer targetCalories;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Integer getHeightCm() {
        return heightCm;
    }

    public void setHeightCm(Integer heightCm) {
        this.heightCm = heightCm;
    }

    public Integer getAge() {
        return age;
    }

    public void setAge(Integer age) {
        this.age = age;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getGoal() {
        return goal;
    }

    public void setGoal(String goal) {
        this.goal = goal;
    }

    public String getEnvironment() {
        return environment;
    }

    public void setEnvironment(String environment) {
        this.environment = environment;
    }

    public String getActivityLevel() {
        return activityLevel;
    }

    public void setActivityLevel(String activityLevel) {
        this.activityLevel = activityLevel;
    }

    public String getAllergy() {
        return allergy;
    }

    public void setAllergy(String allergy) {
        this.allergy = allergy;
    }

    public Double getTargetWeightKg() {
        return targetWeightKg;
    }

    public void setTargetWeightKg(Double targetWeightKg) {
        this.targetWeightKg = targetWeightKg;
    }

    public LocalDate getTargetDate() {
        return targetDate;
    }

    public void setTargetDate(LocalDate targetDate) {
        this.targetDate = targetDate;
    }

    public Integer getTargetCalories() {
        return targetCalories;
    }

    public void setTargetCalories(Integer targetCalories) {
        this.targetCalories = targetCalories;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}

