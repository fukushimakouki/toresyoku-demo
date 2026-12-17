package com.example.toresyoku.entity;

import java.time.LocalDate;

/** 1人1日1件の歩数。未入力の日は行を作らず、0歩も記録できる。 */
public class StepLog {

    private Long userId;
    private LocalDate loggedOn;
    private Integer steps;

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

    public Integer getSteps() {
        return steps;
    }

    public void setSteps(Integer steps) {
        this.steps = steps;
    }
}

