package com.example.toresyoku.entity;

import java.time.LocalDateTime;

/**
 * `chat_exchange` テーブルの1行。ダッシュボードのチャットでの、相談1つと AI の返答1つの組。
 *
 * <p>食事と運動のチャットは {@link #topic} で分ける。
 */
public class ChatExchange {

    public static final String TOPIC_MEAL = "meal";
    public static final String TOPIC_WORKOUT = "workout";

    private Long id;
    private Long userId;
    /** {@link #TOPIC_MEAL} か {@link #TOPIC_WORKOUT}。 */
    private String topic;
    private String message;
    private String reply;
    /** モック（サンプル）の返答なら true。画面で「サンプル回答」と添える。 */
    private boolean sample;
    /** 返答に含まれた献立（meal）か運動（training）の JSON。参考動画を探すのに使う。無ければ null。 */
    private String menuJson;
    private LocalDateTime createdAt;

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

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getReply() {
        return reply;
    }

    public void setReply(String reply) {
        this.reply = reply;
    }

    public boolean isSample() {
        return sample;
    }

    public void setSample(boolean sample) {
        this.sample = sample;
    }

    public String getMenuJson() {
        return menuJson;
    }

    public void setMenuJson(String menuJson) {
        this.menuJson = menuJson;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}

