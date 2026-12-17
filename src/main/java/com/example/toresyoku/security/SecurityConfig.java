package com.example.toresyoku.security;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 認証の設定。
 *
 * <p>トップ（`/`）は誰でも開ける。中身は無く、ログイン済みならダッシュボード、未ログインならログイン画面へ送る。
 * ここに書いていない画面は自動でログイン必須になる。
 */
@Configuration
public class SecurityConfig {

    /** ログインを覚えておく日数。 */
    private static final int REMEMBER_ME_DAYS = 30;

    @Bean
    SecurityFilterChain filterChain(
            HttpSecurity http,
            UserDetailsService userDetailsService,
            @Value("${toresyoku.remember-me.key-file:.local/remember-me.key}") String rememberMeKeyFile)
            throws Exception {
        String rememberMeKey = rememberMeKey(Path.of(rememberMeKeyFile));
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/login", "/signup", "/error",
                                "/css/**", "/js/**", "/images/**")
                        .permitAll()
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        // ログイン後は行き先をダッシュボードに固定する。
                        .defaultSuccessUrl("/dashboard", true)
                        .permitAll())
                // ブラウザーを閉じてもログインしたままにする（毎回ログインし直す手間を省く）。
                // ログアウトすれば消える。パスワードを変えた場合も、保存したハッシュが変わるので無効になる。
                .rememberMe(remember -> remember
                        .key(rememberMeKey)
                        .userDetailsService(userDetailsService)
                        .alwaysRemember(true)
                        .tokenValiditySeconds(REMEMBER_ME_DAYS * 24 * 60 * 60))
                .logout(logout -> logout
                        .logoutSuccessUrl("/login?logout")
                        .permitAll());
        return http.build();
    }

    /**
     * ログイン保持のクッキーに署名する鍵。初回起動時にランダムに作ってファイルに保存し、以後は同じものを使う。
     *
     * <p>コードに固定の鍵を書くと、GitHub で見た人がクッキーを偽造できてしまう。
     * 再起動のたびに作り直すとログイン保持が毎回切れる。なのでファイルに1つだけ持つ。
     * 置き場所（.local/）は .gitignore 済み。
     */
    static String rememberMeKey(Path path) throws IOException {
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
        if (!Files.exists(path)) {
            byte[] bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
            try {
                Files.writeString(path, Base64.getEncoder().encodeToString(bytes), StandardOpenOption.CREATE_NEW);
            } catch (FileAlreadyExistsException ignored) {
                // 同時に起動した別のプロセスが先に作った。そちらを使う。
            }
        }
        return Files.readString(path).trim();
    }

    /**
     * パスワードは BCrypt でハッシュ化して保存する。平文は保存も比較もしない。
     * ハッシュは毎回違う値になるので、照合は必ず PasswordEncoder に任せること。
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

