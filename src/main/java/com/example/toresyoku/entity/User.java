package com.example.toresyoku.entity;

import java.time.LocalDateTime;

/**
 * `user` テーブルの1行。ログインするアカウントそのもの。
 *
 * <p>身長・体重などのプロフィールはこのクラスに持たせず、後の工程で
 * `profile` テーブルへ分ける。ここはログインに必要な最小限だけ。
 */
public class User {

    private Long id;
    private String loginId;
    private String displayName;
    /** BCrypt ハッシュ。平文パスワードはどこにも保存しない。 */
    private String passwordHash;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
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

