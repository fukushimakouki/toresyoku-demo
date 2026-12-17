package com.example.toresyoku.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * `activity_log` テーブルの1行。実際に食べたもの・やった運動の記録。
 *
 * <p>提案（{@link Suggestion}）や実施チェック（{@link TrainingLog} / {@link MealLog}）とは別物で、
 * 提案と関係なく自分で付ける日記にあたる。食事と運動は {@link #kind} で分ける。
 */
public class ActivityLog {

    public static final String KIND_MEAL = "MEAL";
    public static final String KIND_TRAINING = "TRAINING";

    private Long id;
    private Long userId;
    /** {@link #KIND_MEAL} か {@link #KIND_TRAINING}。 */
    private String kind;
    private LocalDate recordedOn;
    private String title;
    private String detail;
    /** 食事だけ。朝食 / 昼食 / 夕食 / 間食。区分なしは null（ダッシュボードの初期値も区分なし）。 */
    private String mealType;
    /** 食事だけ。 */
    private String quantity;
    /** 運動だけ。 */
    private Integer minutes;
    private Integer sets;
    private Integer reps;
    /** 摂取（食事）または消費（運動）kcal。未入力なら null で、集計に含めない。 */
    private Integer calories;
    /** 食事だけ。栄養素（g、0.1g単位）。ダッシュボードで入れる。未入力なら null。 */
    private Double proteinG;
    private Double fatG;
    private Double carbohydratesG;
    private Double fiberG;
    private Double saltG;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public boolean isMeal() {
        return KIND_MEAL.equals(kind);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public LocalDate getRecordedOn() {
        return recordedOn;
    }

    public void setRecordedOn(LocalDate recordedOn) {
        this.recordedOn = recordedOn;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDetail() {
        return detail;
    }

    public void setDetail(String detail) {
        this.detail = detail;
    }

    public String getMealType() {
        return mealType;
    }

    public void setMealType(String mealType) {
        this.mealType = mealType;
    }

    public String getQuantity() {
        return quantity;
    }

    public void setQuantity(String quantity) {
        this.quantity = quantity;
    }

    public Integer getMinutes() {
        return minutes;
    }

    public void setMinutes(Integer minutes) {
        this.minutes = minutes;
    }

    public Integer getSets() {
        return sets;
    }

    public void setSets(Integer sets) {
        this.sets = sets;
    }

    public Integer getReps() {
        return reps;
    }

    public void setReps(Integer reps) {
        this.reps = reps;
    }

    public Integer getCalories() {
        return calories;
    }

    public void setCalories(Integer calories) {
        this.calories = calories;
    }

    public Double getProteinG() {
        return proteinG;
    }

    public void setProteinG(Double proteinG) {
        this.proteinG = proteinG;
    }

    public Double getFatG() {
        return fatG;
    }

    public void setFatG(Double fatG) {
        this.fatG = fatG;
    }

    public Double getCarbohydratesG() {
        return carbohydratesG;
    }

    public void setCarbohydratesG(Double carbohydratesG) {
        this.carbohydratesG = carbohydratesG;
    }

    public Double getFiberG() {
        return fiberG;
    }

    public void setFiberG(Double fiberG) {
        this.fiberG = fiberG;
    }

    public Double getSaltG() {
        return saltG;
    }

    public void setSaltG(Double saltG) {
        this.saltG = saltG;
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

