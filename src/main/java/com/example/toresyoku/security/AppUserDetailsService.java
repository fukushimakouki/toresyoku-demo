package com.example.toresyoku.security;

import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.example.toresyoku.entity.User;
import com.example.toresyoku.mapper.UserMapper;

/**
 * ログインIDから DB のユーザーを引いて Spring Security に渡す。
 * パスワードの照合は Spring Security 側が {@link SecurityConfig} の PasswordEncoder で行う。
 */
@Service
public class AppUserDetailsService implements UserDetailsService {

    private final UserMapper userMapper;

    public AppUserDetailsService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public LoginUser loadUserByUsername(String loginId) throws UsernameNotFoundException {
        User user = userMapper.findByLoginId(loginId);
        if (user == null) {
            // 「そのIDは存在しない」と「パスワードが違う」を画面上で区別させないため、
            // メッセージは Spring Security 既定の「ユーザー名またはパスワードが違います」に任せる。
            throw new UsernameNotFoundException("ユーザーが見つかりません: " + loginId);
        }
        return new LoginUser(user);
    }
}

