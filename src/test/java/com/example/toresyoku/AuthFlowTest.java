package com.example.toresyoku;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.example.toresyoku.entity.User;
import com.example.toresyoku.entity.Profile;
import com.example.toresyoku.mapper.ProfileMapper;
import com.example.toresyoku.mapper.UserMapper;
import com.example.toresyoku.support.Databases;

/**
 * 登録 → ログイン → 提案画面 の一連が通ることの確認。
 *
 * <p>@Transactional なのでテスト後にロールバックされ、登録したユーザーは残らない。
 */
@SpringBootTest(properties = "gemini.mock=true")
@AutoConfigureMockMvc
@Transactional
class AuthFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private ProfileMapper profileMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeAll
    static void requireDatabase() {
        Databases.assumeRunning();
    }

    @Test
    void トップは未ログインならログイン画面へ送る() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void ダッシュボードは未ログインならログイン画面へ飛ばされる() throws Exception {
        mockMvc.perform(get("/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/api/records"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void 認証画面は未ログインで表示できフォームにCSRFが含まれる() throws Exception {
        for (String path : new String[] { "/login", "/signup" }) {
            mockMvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("src=\"/images/auth-brand.webp\"")))
                    .andExpect(content().string(containsString("href=\"/css/auth.css\"")))
                    .andExpect(content().string(containsString("action=\"" + path + "\"")))
                    .andExpect(content().string(containsString("name=\"_csrf\"")))
                    .andExpect(content().string(containsString("type=\"submit\"")));
        }
        mockMvc.perform(get("/login"))
                .andExpect(content().string(containsString("href=\"/signup\"")));
        mockMvc.perform(get("/signup"))
                .andExpect(content().string(containsString("href=\"/login\"")));
        mockMvc.perform(get("/images/auth-brand.webp")).andExpect(status().isOk());
        mockMvc.perform(get("/css/auth.css")).andExpect(status().isOk());
    }

    @Test
    void 登録成功とログイン失敗のメッセージを表示できる() throws Exception {
        mockMvc.perform(get("/login").param("signedUp", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("登録が完了しました。作成したユーザーIDでログインしてください。")));
        mockMvc.perform(get("/login").param("error", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ユーザーIDまたはパスワードが違います。")));
    }

    @Test
    void 登録してログインし提案画面に入れる() throws Exception {
        String loginId = "flow_" + System.nanoTime();

        mockMvc.perform(signup()
                        .param("loginId", loginId)
                        .param("displayName", "テスト花子")
                        .param("password", "password123")
                        .param("passwordConfirm", "password123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?signedUp"));

        User saved = userMapper.findByLoginId(loginId);
        assertThat(saved).isNotNull();
        assertThat(saved.getPasswordHash())
                .as("平文のまま保存していない").isNotEqualTo("password123");
        assertThat(passwordEncoder.matches("password123", saved.getPasswordHash()))
                .as("BCryptハッシュとして照合できる").isTrue();
        Profile profile = profileMapper.findByUserId(saved.getId());
        assertThat(profile).isNotNull();
        assertThat(profile.getAge()).isEqualTo(20);
        assertThat(profile.getHeightCm()).isEqualTo(170);

        var login = mockMvc.perform(formLogin().user(loginId).password("password123"))
                .andExpect(authenticated())
                .andExpect(redirectedUrl("/dashboard"))
                // ブラウザーを閉じてもログインしたままにするクッキー（30日）。
                .andExpect(cookie().exists("remember-me"))
                .andExpect(cookie().maxAge("remember-me", 30 * 24 * 60 * 60))
                .andReturn();

        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(session).isNotNull();
        mockMvc.perform(get("/dashboard").session(session))
                .andExpect(status().isOk())
                .andExpect(authenticated().withUsername(loginId));
        mockMvc.perform(get("/").session(session))
                .andExpect(redirectedUrl("/dashboard"));

        mockMvc.perform(post("/logout").session(session).with(csrf()))
                .andExpect(redirectedUrl("/login?logout"))
                .andExpect(unauthenticated())
                .andExpect(cookie().maxAge("remember-me", 0));

        mockMvc.perform(formLogin().user(loginId).password("wrong-password"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void パスワードが一致しなければ登録できない() throws Exception {
        String loginId = "mismatch_" + System.nanoTime();
        mockMvc.perform(signup()
                        .param("loginId", loginId)
                        .param("displayName", "テスト次郎")
                        .param("password", "password123")
                        .param("passwordConfirm", "password124"))
                .andExpect(status().isOk())
                .andExpect(view().name("signup"))
                .andExpect(model().attributeHasFieldErrors("form", "passwordConfirm"))
                .andExpect(content().string(containsString("パスワードが一致しません")))
                .andExpect(content().string(containsString("value=\"" + loginId + "\"")))
                .andExpect(content().string(containsString("value=\"170\"")))
                .andExpect(content().string(not(containsString("value=\"password123\""))))
                .andExpect(content().string(not(containsString("value=\"password124\""))));
        assertThat(userMapper.findByLoginId(loginId)).isNull();
    }

    @Test
    void 同じIDでは登録できず既存ユーザーは変更されない() throws Exception {
        String loginId = "duplicate_" + System.nanoTime();
        mockMvc.perform(signup()
                        .param("loginId", loginId).param("displayName", "最初のユーザー")
                        .param("password", "password123").param("passwordConfirm", "password123"))
                .andExpect(redirectedUrl("/login?signedUp"));
        mockMvc.perform(signupWith(Map.of("age", "35", "heightCm", "180"))
                        .param("loginId", loginId).param("displayName", "別のユーザー")
                        .param("password", "another1234").param("passwordConfirm", "another1234"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "loginId"))
                .andExpect(content().string(containsString("value=\"35\"")))
                .andExpect(content().string(containsString("value=\"180\"")))
                .andExpect(content().string(containsString("このログインIDは既に使われています")));
        User saved = userMapper.findByLoginId(loginId);
        assertThat(saved.getDisplayName()).isEqualTo("最初のユーザー");
        assertThat(passwordEncoder.matches("password123", saved.getPasswordHash())).isTrue();
        assertThat(profileMapper.findByUserId(saved.getId()).getAge()).isEqualTo(20);
    }

    @Test
    void 入力不備はサーバー側でも拒否され各項目にエラーが表示される() throws Exception {
        mockMvc.perform(signup()
                        .param("loginId", "invalid@example.com").param("displayName", "a".repeat(51))
                        .param("password", "short").param("passwordConfirm", "short"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "loginId", "displayName", "password"))
                .andExpect(content().string(containsString("id=\"loginId-error\"")))
                .andExpect(content().string(containsString("id=\"displayName-error\"")))
                .andExpect(content().string(containsString("id=\"password-error\"")))
                .andExpect(content().string(containsString("aria-invalid=\"true\"")));
        assertThat(userMapper.findByLoginId("invalid@example.com")).isNull();
    }

    @Test
    void 任意項目が空欄でも登録でき表示名にはユーザーIDを使う() throws Exception {
        String loginId = "minimal_" + System.nanoTime();
        mockMvc.perform(signup().param("loginId", loginId)
                        .param("password", "password123").param("passwordConfirm", "password123")
                        .param("displayName", " ").param("allergy", "").param("goal", "")
                        .param("targetWeightKg", "").param("targetDate", "").param("targetCalories", ""))
                .andExpect(redirectedUrl("/login?signedUp"));
        User saved = userMapper.findByLoginId(loginId);
        assertThat(saved.getDisplayName()).isEqualTo(loginId);
        Profile profile = profileMapper.findByUserId(saved.getId());
        assertThat(profile.getGender()).isEqualTo("男性");
        assertThat(profile.getActivityLevel()).isEqualTo("座って過ごすことが多い");
        assertThat(profile.getEnvironment()).isEqualTo("自宅（自重トレのみ）");
        assertThat(profile.getGoal()).isEmpty();
        assertThat(profile.getAllergy()).isEmpty();
        assertThat(profile.getTargetWeightKg()).isNull();
        assertThat(profile.getTargetDate()).isNull();
        assertThat(profile.getTargetCalories()).isNull();
    }

    @Test
    void 目標を設定せずに登録してもダッシュボードを開ける() throws Exception {
        String loginId = "no_goal_" + System.nanoTime();
        mockMvc.perform(signup().param("loginId", loginId)
                        .param("password", "password123").param("passwordConfirm", "password123"))
                .andExpect(redirectedUrl("/login?signedUp"));
        User saved = userMapper.findByLoginId(loginId);
        assertThat(profileMapper.findByUserId(saved.getId()).getGoal()).isEmpty();

        var login = mockMvc.perform(formLogin().user(loginId).password("password123"))
                .andExpect(authenticated()).andExpect(redirectedUrl("/dashboard"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(session).isNotNull();

        mockMvc.perform(get("/dashboard").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"));
    }

    @Test
    void 廃止した古い画面のURLはダッシュボードへ送る() throws Exception {
        String loginId = "legacy_" + System.nanoTime();
        mockMvc.perform(signup().param("loginId", loginId)
                        .param("password", "password123").param("passwordConfirm", "password123"))
                .andExpect(redirectedUrl("/login?signedUp"));
        var login = mockMvc.perform(formLogin().user(loginId).password("password123")).andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        for (String path : new String[] { "/home", "/suggest", "/history", "/history/1", "/records",
                "/logs/meals", "/logs/training/new", "/weight", "/profile" }) {
            mockMvc.perform(get(path).session(session))
                    .andExpect(redirectedUrl("/dashboard"));
        }
        // 未ログインなら、転送より先にログイン画面へ送られる。
        mockMvc.perform(get("/history"))
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void 任意項目も含めた登録内容がプロフィールとAPIに保存される() throws Exception {
        String loginId = "full_" + System.nanoTime();
        mockMvc.perform(signupWith(Map.of("age", "25", "heightCm", "172", "gender", "回答しない",
                                        "activityLevel", "通学・買い物などで歩く", "environment", "ジムに通える"))
                        .param("loginId", loginId).param("displayName", " テスト登録 ")
                        .param("password", "password123").param("passwordConfirm", "password123")
                        .param("allergy", " 卵・牛乳 ").param("goal", "筋肉をつけたい")
                        .param("targetWeightKg", "70.5").param("targetDate", "2026-12-12")
                        .param("targetCalories", "2200"))
                .andExpect(redirectedUrl("/login?signedUp"));
        User saved = userMapper.findByLoginId(loginId);
        assertThat(saved.getDisplayName()).isEqualTo("テスト登録");
        Profile profile = profileMapper.findByUserId(saved.getId());
        assertThat(profile.getAge()).isEqualTo(25);
        assertThat(profile.getHeightCm()).isEqualTo(172);
        assertThat(profile.getGender()).isEqualTo("回答しない");
        assertThat(profile.getActivityLevel()).isEqualTo("通学・買い物などで歩く");
        assertThat(profile.getEnvironment()).isEqualTo("ジムに通える");
        assertThat(profile.getGoal()).isEqualTo("筋肉をつけたい");
        assertThat(profile.getAllergy()).isEqualTo("卵・牛乳");
        assertThat(profile.getTargetWeightKg()).isEqualTo(70.5);
        assertThat(profile.getTargetDate()).isEqualTo(LocalDate.of(2026, 12, 12));
        assertThat(profile.getTargetCalories()).isEqualTo(2200);
        var login = mockMvc.perform(formLogin().user(loginId).password("password123"))
                .andExpect(authenticated()).andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        String settings = mockMvc.perform(get("/api/dashboard-profile").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(settings).contains("\"targetCalories\":2200", "\"targetWeightKg\":70.5", "\"targetDate\":\"2026-12-12\"");
    }

    @Test
    void 年齢と身長と全プルダウン項目は必須である() throws Exception {
        String loginId = "required_" + System.nanoTime();
        mockMvc.perform(post("/signup").with(csrf()).param("loginId", loginId)
                        .param("password", "password123").param("passwordConfirm", "password123"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "age", "heightCm", "gender", "activityLevel", "environment"));
        assertThat(userMapper.findByLoginId(loginId)).isNull();
    }

    @Test
    void 範囲外や選択肢外や変換できない値では登録できない() throws Exception {
        String[][] invalidValues = {
                { "age", "" }, { "heightCm", "" }, { "gender", "" },
                { "activityLevel", "" }, { "environment", "" },
                { "age", "14" }, { "age", "91" }, { "age", "abc" },
                { "heightCm", "99" }, { "heightCm", "251" }, { "heightCm", "abc" },
                { "gender", "invalid" }, { "activityLevel", "invalid" }, { "environment", "invalid" },
                { "goal", "invalid" }, { "allergy", "a".repeat(201) },
                { "targetWeightKg", "29.9" }, { "targetWeightKg", "200.1" }, { "targetWeightKg", "70.25" },
                { "targetWeightKg", "abc" }, { "targetDate", "not-a-date" },
                { "targetCalories", "499" }, { "targetCalories", "10001" }, { "targetCalories", "abc" }
        };
        for (String[] invalid : invalidValues) {
            String loginId = "invalid_" + System.nanoTime();
            mockMvc.perform(signupWith(Map.of(invalid[0], invalid[1])).param("loginId", loginId)
                            .param("password", "password123").param("passwordConfirm", "password123"))
                    .andExpect(status().isOk())
                    .andExpect(model().attributeHasFieldErrors("form", invalid[0]));
            assertThat(userMapper.findByLoginId(loginId)).as(invalid[0] + "=" + invalid[1]).isNull();
        }
    }

    @Test
    void CSRFなしでは登録もログインもできない() throws Exception {
        String loginId = "csrf_" + System.nanoTime();
        mockMvc.perform(post("/signup")
                        .param("loginId", loginId).param("displayName", "CSRF確認")
                        .param("password", "password123").param("passwordConfirm", "password123"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/login").param("username", loginId).param("password", "password123"))
                .andExpect(status().isForbidden())
                .andExpect(unauthenticated());
        assertThat(userMapper.findByLoginId(loginId)).isNull();
    }

    @Test
    void UTF8で72バイトを超えるパスワードは登録エラーになりユーザーを作らない() throws Exception {
        for (String password : new String[] { "a".repeat(73), "あ".repeat(25), "😀".repeat(19) }) {
            String loginId = "long_password_" + System.nanoTime();
            mockMvc.perform(signup().param("loginId", loginId)
                            .param("password", password).param("passwordConfirm", password))
                    .andExpect(status().isOk())
                    .andExpect(view().name("signup"))
                    .andExpect(model().attributeHasFieldErrors("form", "password"))
                    .andExpect(content().string(containsString("id=\"password-error\"")));
            assertThat(userMapper.findByLoginId(loginId)).isNull();
        }
    }

    @Test
    void UTF8で72バイト以内なら日本語や絵文字のパスワードで登録してログインできる() throws Exception {
        for (String password : new String[] { "a".repeat(72), "あ".repeat(24), "😀".repeat(18) }) {
            String loginId = "unicode_password_" + System.nanoTime();
            mockMvc.perform(signup().param("loginId", loginId)
                            .param("password", password).param("passwordConfirm", password))
                    .andExpect(redirectedUrl("/login?signedUp"));
            assertThat(passwordEncoder.matches(password, userMapper.findByLoginId(loginId).getPasswordHash())).isTrue();
            mockMvc.perform(formLogin().user(loginId).password(password))
                    .andExpect(authenticated()).andExpect(redirectedUrl("/dashboard"));
        }
    }

    @Test
    void 長すぎるパスワードでのログインは通常の認証失敗になる() throws Exception {
        String loginId = "login_length_" + System.nanoTime();
        mockMvc.perform(signup().param("loginId", loginId)
                        .param("password", "password123").param("passwordConfirm", "password123"))
                .andExpect(redirectedUrl("/login?signedUp"));
        for (String password : new String[] { "a".repeat(73), "あ".repeat(25) }) {
            mockMvc.perform(formLogin().user(loginId).password(password))
                    .andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));
        }
    }

    private MockHttpServletRequestBuilder signup() {
        return signupWith(Map.of());
    }

    private MockHttpServletRequestBuilder signupWith(Map<String, String> overrides) {
        Map<String, String> values = new LinkedHashMap<>(Map.of(
                "age", "20", "heightCm", "170", "gender", "男性",
                "activityLevel", "座って過ごすことが多い", "environment", "自宅（自重トレのみ）"));
        values.putAll(overrides);
        MockHttpServletRequestBuilder request = post("/signup").with(csrf());
        values.forEach(request::param);
        return request;
    }
}

