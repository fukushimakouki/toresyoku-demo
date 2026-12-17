package com.example.toresyoku.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.example.toresyoku.entity.User;
import com.example.toresyoku.support.Databases;

/**
 * DB と MyBatis の疎通確認。
 *
 * <p>MySQL(XAMPP) が動いていない環境では自動的にスキップする。DB を立てていない
 * メンバーの `gradlew build` を落とさないため。
 *
 * <p>@Transactional が付いているのでテスト終了時にロールバックされ、
 * 開発用DBにデータは残らない。
 */
@SpringBootTest
@Transactional
class UserMapperTest {

    @Autowired
    private UserMapper userMapper;

    @BeforeAll
    static void requireDatabase() {
        Databases.assumeRunning();
    }

    @Test
    void 登録したユーザーをログインIDで引ける() {
        User user = new User();
        user.setLoginId("test_" + System.nanoTime());
        user.setDisplayName("テスト太郎");
        user.setPasswordHash("$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummyhash");

        userMapper.insert(user);

        assertThat(user.getId()).as("AUTO_INCREMENT の id が書き戻される").isNotNull();

        User found = userMapper.findByLoginId(user.getLoginId());
        assertThat(found).isNotNull();
        assertThat(found.getDisplayName()).isEqualTo("テスト太郎");
        assertThat(found.getCreatedAt()).as("DB側のDEFAULTで入る").isNotNull();
        assertThat(userMapper.existsByLoginId(user.getLoginId())).isTrue();
        assertThat(userMapper.existsByLoginId("no_such_login_id")).isFalse();
    }
}

