package com.example.toresyoku.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * `weight_log` テーブルの1行。1人1日1件。
 *
 * <p>提案画面で入力した体重もここに入る。体重の置き場をここ1つに絞っている。
 */
public class WeightLog {

    private Long id;
    private Long userId;
    private LocalDate loggedOn;
    /** 0.1kg 単位。DB は DECIMAL(4,1)。 */
    private Double weightKg;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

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

    public LocalDate getLoggedOn() {
        return loggedOn;
    }

    public void setLoggedOn(LocalDate loggedOn) {
        this.loggedOn = loggedOn;
    }

    public Double getWeightKg() {
        return weightKg;
    }

    public void setWeightKg(Double weightKg) {
        this.weightKg = weightKg;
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

