package com.example.toresyoku.security;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.example.toresyoku.entity.User;

/**
 * ログイン中のユーザー。Spring Security が認証済みの本人として持ち回る。
 *
 * <p>id を持たせてあるので、Controller は @AuthenticationPrincipal で受け取るだけで
 * 「誰のデータか」が分かる。工程3以降のプロフィール・体重記録・履歴は全てこの id にぶら下げる。
 */
public class LoginUser implements UserDetails {

    private final Long id;
    private final String loginId;
    private String displayName;
    private final String passwordHash;

    public LoginUser(User user) {
        this.id = user.getId();
        this.loginId = user.getLoginId();
        this.displayName = user.getDisplayName();
        this.passwordHash = user.getPasswordHash();
    }

    public Long getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    /** 本人がプロフィールを保存したら、現在のセッションの表示名にも反映する。 */
    public void updateDisplayName(String displayName) {
        this.displayName = displayName;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // 役割の区別（管理者など）は今は無いので、全員 ROLE_USER。
        return List.of(new SimpleGrantedAuthority("ROLE_USER"));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return loginId;
    }
}


