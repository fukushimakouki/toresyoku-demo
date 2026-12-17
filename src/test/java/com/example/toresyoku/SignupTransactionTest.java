package com.example.toresyoku;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

import com.example.toresyoku.dto.SignupForm;
import com.example.toresyoku.mapper.UserMapper;
import com.example.toresyoku.service.UserService;
import com.example.toresyoku.support.Databases;

/** テスト側のトランザクションを使わず、登録サービス自身のロールバックを確認する。 */
@SpringBootTest
class SignupTransactionTest {

    @Autowired
    private UserService userService;

    @Autowired
    private UserMapper userMapper;

    @BeforeAll
    static void requireDatabase() {
        Databases.assumeRunning();
    }

    @Test
    void プロフィール保存に失敗した場合はユーザーの作成も取り消される() {
        SignupForm form = new SignupForm();
        String loginId = "rollback_" + System.nanoTime();
        form.setLoginId(loginId);
        form.setPassword("password123");
        form.setPasswordConfirm("password123");
        form.setHeightCm(170);
        form.setGender("男性");
        form.setActivityLevel("座って過ごすことが多い");
        form.setEnvironment("自宅（自重トレのみ）");
        // MVC の検証を通さず必須年齢を省き、プロフィールの NOT NULL 制約で失敗させる。
        assertThatThrownBy(() -> userService.register(form)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(userMapper.findByLoginId(loginId)).isNull();
    }
}

