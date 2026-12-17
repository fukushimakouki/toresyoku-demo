package com.example.toresyoku;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.example.toresyoku.dto.ChatRequest;
import com.example.toresyoku.dto.AiActivityRecord;
import com.example.toresyoku.dto.DailyRecord;
import com.example.toresyoku.dto.DashboardProfileSettings;
import com.example.toresyoku.entity.ActivityLog;
import com.example.toresyoku.entity.ChatExchange;
import com.example.toresyoku.entity.Profile;
import com.example.toresyoku.entity.User;
import com.example.toresyoku.mapper.ActivityLogMapper;
import com.example.toresyoku.mapper.ProfileMapper;
import com.example.toresyoku.mapper.UserMapper;
import com.example.toresyoku.security.LoginUser;
import com.example.toresyoku.service.ChatHistoryService;
import com.example.toresyoku.service.DashboardRecordService;
import com.example.toresyoku.service.WeightLogService;
import com.example.toresyoku.support.Databases;

import tools.jackson.databind.ObjectMapper;

/**
 * ダッシュボードの画面と API（記録の読み書き・プロフィール設定・チャット・カロリー推定）。
 *
 * <p>AI は gemini.mock=true で呼ばない。チャットはサンプル、カロリー推定は 503 になる。
 */
@SpringBootTest(properties = "gemini.mock=true")
@AutoConfigureMockMvc
@Transactional
class DashboardTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private ProfileMapper profileMapper;

    @Autowired
    private DashboardRecordService recordService;

    @Autowired
    private ActivityLogMapper activityLogMapper;

    @Autowired
    private WeightLogService weightLogService;

    @Autowired
    private ChatHistoryService chatHistoryService;

    private LoginUser loginUser;
    private LoginUser otherUser;

    @BeforeAll
    static void requireDatabase() {
        Databases.assumeRunning();
    }

    @BeforeEach
    void ユーザーを2人用意する() {
        loginUser = createUser("dash", true);
        otherUser = createUser("dash_other", true);
    }

    private LoginUser createUser(String prefix, boolean withProfile) {
        User user = new User();
        user.setLoginId(prefix + "_" + System.nanoTime());
        user.setDisplayName("テスト七郎");
        user.setPasswordHash("$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummyhash");
        userMapper.insert(user);

        if (withProfile) {
            Profile profile = new Profile();
            profile.setUserId(user.getId());
            profile.setHeightCm(172);
            profile.setAge(19);
            profile.setGender("男性");
            profile.setGoal("体を絞りたい");
            profile.setEnvironment("自宅（自重トレのみ）");
            profile.setAllergy("");
            profileMapper.upsert(profile);
        }
        return new LoginUser(user);
    }

    private String json(Object value) {
        return objectMapper.writeValueAsString(value);
    }

    private DailyRecord 保存する(LoginUser as, DailyRecord day) throws Exception {
        String body = mockMvc.perform(put("/api/records").with(user(as)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(day)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(body, DailyRecord.class);
    }

    @Test
    void ダッシュボードが表示できる() throws Exception {
        mockMvc.perform(get("/dashboard").with(user(loginUser)))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("aria-label=\"メインナビゲーション\"")))
                .andExpect(content().string(Matchers.containsString("/js/dashboard/app.js")))
                .andExpect(content().string(Matchers.containsString("/js/daily-energy.js")))
                .andExpect(content().string(Matchers.containsString("profileUrl: \"\\/api\\/dashboard-profile\"")));
    }

    @Test
    void mainの画面スタイルとカロリー計算を読み込みログアウトはCSRF付きのPOSTにする() throws Exception {
        String html = mockMvc.perform(get("/dashboard").with(user(loginUser)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("/css/dashboard/brand.css", "/css/dashboard/energy.css",
                "/js/dashboard/energy.js", "/js/dashboard/reports.js",
                "/images/brand.jpg", "id=\"logout-form\"", "action=\"/logout\"", "name=\"_csrf\"");
        assertThat(html).doesNotContain("/js/record.js", "/css/record.css",
                "デザインプレビュー", "この画面について", "localStorage.getItem");
    }

    @Test
    void 新しいプロフィール画面から日常活動と基本情報を本人だけが更新できる() throws Exception {
        var settings = new DashboardProfileSettings("変更した表示名", 25, "女性", 171,
                "健康を維持したい", "ジムに通える", "卵", 64.5, LocalDate.of(2027, 2, 1), 2000,
                "通学・買い物などで歩く");
        String oldHash = userMapper.findById(loginUser.getId()).getPasswordHash();
        mockMvc.perform(put("/api/dashboard-profile").with(user(loginUser)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(settings)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.activityLevel").value(settings.activityLevel()));
        Profile saved = profileMapper.findByUserId(loginUser.getId());
        assertThat(saved.getAge()).isEqualTo(25);
        assertThat(saved.getGender()).isEqualTo("女性");
        assertThat(saved.getHeightCm()).isEqualTo(171);
        assertThat(saved.getActivityLevel()).isEqualTo(settings.activityLevel());
        assertThat(saved.getTargetCalories()).isEqualTo(2000);
        assertThat(userMapper.findById(loginUser.getId()).getPasswordHash()).isEqualTo(oldHash);
        assertThat(profileMapper.findByUserId(otherUser.getId()).getHeightCm()).isEqualTo(172);
        mockMvc.perform(get("/api/dashboard-profile").with(user(loginUser)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("変更した表示名"))
                .andExpect(jsonPath("$.activityLevel").value(settings.activityLevel()))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mockMvc.perform(get("/api/dashboard-profile").with(user(otherUser)))
                .andExpect(jsonPath("$.displayName").value("テスト七郎"));

        var cleared = new DashboardProfileSettings(settings.displayName(), settings.age(), settings.gender(),
                settings.heightCm(), settings.goal(), settings.environment(), settings.allergy(),
                null, null, null, null);
        mockMvc.perform(put("/api/dashboard-profile").with(user(loginUser)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(cleared)))
                .andExpect(status().isOk());
        assertThat(profileMapper.findByUserId(loginUser.getId()).getActivityLevel()).isNull();
        assertThat(profileMapper.findByUserId(loginUser.getId()).getTargetCalories()).isNull();
    }

    @Test
    void 新しいプロフィールAPIも不正な活動設定とCSRFなしの保存を拒否する() throws Exception {
        var invalid = new DashboardProfileSettings("テスト", 20, "男性", 171,
                "健康を維持したい", "外を走れる", "", null, null, null, "不正な活動");
        String body = objectMapper.writeValueAsString(invalid);
        mockMvc.perform(put("/api/dashboard-profile").with(user(loginUser)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/dashboard-profile").with(user(loginUser))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        assertThat(profileMapper.findByUserId(loginUser.getId()).getHeightCm()).isEqualTo(172);
    }

    @Test
    void プロフィール全項目を本人だけが更新できる() throws Exception {
        var settings = new DashboardProfileSettings("変更した表示名", 25, "回答しない", 171,
                "健康を維持したい", "ジムに通える", "卵", 64.5, LocalDate.of(2027, 2, 1), 2000, null);
        String oldHash = userMapper.findById(loginUser.getId()).getPasswordHash();
        mockMvc.perform(put("/api/dashboard-profile").with(user(loginUser)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(settings)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("変更した表示名"));
        Profile saved = profileMapper.findByUserId(loginUser.getId());
        assertThat(saved.getAge()).isEqualTo(25);
        assertThat(saved.getGender()).isEqualTo("回答しない");
        assertThat(saved.getHeightCm()).isEqualTo(171);
        assertThat(saved.getGoal()).isEqualTo("健康を維持したい");
        assertThat(saved.getEnvironment()).isEqualTo("ジムに通える");
        assertThat(saved.getAllergy()).isEqualTo("卵");
        assertThat(saved.getTargetWeightKg()).isEqualTo(64.5);
        assertThat(saved.getTargetDate()).isEqualTo(LocalDate.of(2027, 2, 1));
        assertThat(saved.getTargetCalories()).isEqualTo(2000);
        assertThat(userMapper.findById(loginUser.getId()).getPasswordHash()).isEqualTo(oldHash);
        assertThat(profileMapper.findByUserId(otherUser.getId()).getHeightCm()).isEqualTo(172);
        mockMvc.perform(get("/api/dashboard-profile").with(user(loginUser)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("変更した表示名"))
                .andExpect(jsonPath("$.age").value(25)).andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void プロフィールの不正値とCSRFなしの保存を拒否する() throws Exception {
        var invalid = new DashboardProfileSettings("テスト", 14, "回答しない", 171,
                "不正な目標", "外を走れる", "", null, null, null, null);
        String body = objectMapper.writeValueAsString(invalid);
        mockMvc.perform(put("/api/dashboard-profile").with(user(loginUser)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/dashboard-profile").with(user(loginUser))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        assertThat(profileMapper.findByUserId(loginUser.getId()).getAge()).isEqualTo(19);
    }

    @Test
    void 任意の目標値を未設定に戻せる() throws Exception {
        var settings = new DashboardProfileSettings("テスト七郎", 19, "男性", 172,
                "筋肉をつけたい", "外を走れる", "", null, null, null, null);
        mockMvc.perform(put("/api/dashboard-profile").with(user(loginUser)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(settings)))
                .andExpect(status().isOk());
        Profile saved = profileMapper.findByUserId(loginUser.getId());
        assertThat(saved.getTargetWeightKg()).isNull();
        assertThat(saved.getTargetDate()).isNull();
        assertThat(saved.getTargetCalories()).isNull();
    }

    @Test
    void 目標を未設定のままプロフィールの他の項目を編集できる() throws Exception {
        var settings = new DashboardProfileSettings("目標未設定", 20, "男性", 172,
                "", "外を走れる", "", 64.5, LocalDate.of(2027, 2, 1), 2000, "通学・買い物などで歩く");
        mockMvc.perform(put("/api/dashboard-profile").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(settings)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.goal").value(""));
        mockMvc.perform(get("/api/dashboard-profile").with(user(loginUser)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.goal").value(""))
                .andExpect(jsonPath("$.age").value(20));
        Profile saved = profileMapper.findByUserId(loginUser.getId());
        assertThat(saved.getGoal()).isEmpty();
        assertThat(saved.getAge()).isEqualTo(20);
        assertThat(saved.getTargetWeightKg()).isEqualTo(64.5);
        assertThat(saved.getTargetCalories()).isEqualTo(2000);

        // ラジオボタンが未選択で、JSON に項目自体がない場合も未設定として扱う。
        mockMvc.perform(put("/api/dashboard-profile").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"displayName":"目標未設定", "age":22, "gender":"男性", "heightCm":172,
                                 "environment":"外を走れる", "allergy":""}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.goal").value(""));
        assertThat(profileMapper.findByUserId(loginUser.getId()).getAge()).isEqualTo(22);
        assertThat(profileMapper.findByUserId(loginUser.getId()).getGoal()).isEmpty();
    }

    @Test
    void 任意の目標でも選択肢にない値は保存できない() throws Exception {
        var invalid = new DashboardProfileSettings("テスト", 25, "男性", 172,
                "選択肢にない目標", "外を走れる", "", null, null, null, null);
        mockMvc.perform(put("/api/dashboard-profile").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());
        assertThat(profileMapper.findByUserId(loginUser.getId()).getAge()).isEqualTo(19);
        assertThat(profileMapper.findByUserId(loginUser.getId()).getGoal()).isEqualTo("体を絞りたい");
    }

    @Test
    void プロフィール未登録ならログイン画面で案内する() throws Exception {
        LoginUser fresh = createUser("dash_fresh", false);
        mockMvc.perform(get("/dashboard").with(user(fresh)))
                .andExpect(redirectedUrl("/login?noProfile"));
        mockMvc.perform(get("/login").param("noProfile", ""))
                .andExpect(content().string(Matchers.containsString("プロフィールが見つかりませんでした。")));
    }

    @Test
    void 一日分を保存すると記録画面と同じ表に入る() throws Exception {
        LocalDate today = LocalDate.now();
        DailyRecord saved = 保存する(loginUser, new DailyRecord(today, 68.4,
                List.of(new DailyRecord.Item(null, "おにぎり", 180), new DailyRecord.Item(null, "味噌汁", null)),
                List.of(new DailyRecord.Item(null, "スクワット 15回", 30))));

        assertThat(saved.date()).isEqualTo(today);
        assertThat(saved.weight()).isEqualTo(68.4);
        assertThat(saved.meals()).extracting(DailyRecord.Item::name).containsExactly("おにぎり", "味噌汁");
        assertThat(saved.meals().get(1).calories()).isNull();
        assertThat(saved.meals()).allSatisfy(item -> assertThat(item.id()).isNotNull());

        // activity_log / weight_log に正しく保存されている。
        assertThat(activityLogMapper.findByRange(loginUser.getId(), ActivityLog.KIND_MEAL, today, today, 50)).hasSize(2);
        assertThat(activityLogMapper.findByRange(loginUser.getId(), ActivityLog.KIND_TRAINING, today, today, 50)).hasSize(1);
        assertThat(weightLogService.latestWeight(loginUser.getId())).isEqualTo(68.4);

        mockMvc.perform(get("/api/records").with(user(loginUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].date").value(today.toString()))
                .andExpect(jsonPath("$[0].meals.length()").value(2));
    }

    @Test
    void AI記録は同じ日の手入力済み記録を消さずに追記する() {
        LocalDate today = LocalDate.now();
        recordService.save(loginUser.getId(), new DailyRecord(today, null,
                List.of(new DailyRecord.Item(null, "手入力の朝食", 300)), List.of()));

        recordService.addFromAi(loginUser.getId(), ActivityLog.KIND_MEAL,
                List.of(new AiActivityRecord(today, "おにぎり2個", 360, "昼食")));
        recordService.addFromAi(loginUser.getId(), ActivityLog.KIND_TRAINING,
                List.of(new AiActivityRecord(today, "ジョギング30分", 240, null)));

        DailyRecord saved = recordService.all(loginUser.getId()).stream()
                .filter(day -> day.date().equals(today)).findFirst().orElseThrow();
        assertThat(saved.meals()).extracting(DailyRecord.Item::name)
                .containsExactly("手入力の朝食", "おにぎり2個");
        assertThat(saved.meals().getLast().mealType()).isEqualTo("昼食");
        assertThat(saved.workouts()).extracting(DailyRecord.Item::name)
                .containsExactly("ジョギング30分");
        assertThat(saved.workouts().getFirst().calories()).isEqualTo(240);
    }

    @Test
    void 送らなかった行は消え名前とカロリーを直しても量などの詳細は残る() throws Exception {
        LocalDate today = LocalDate.now();
        // 量などの詳細まで入っている食事。
        ActivityLog detailed = new ActivityLog();
        detailed.setUserId(loginUser.getId());
        detailed.setKind(ActivityLog.KIND_MEAL);
        detailed.setRecordedOn(today);
        detailed.setMealType("夕食");
        detailed.setTitle("カレー");
        detailed.setDetail("");
        detailed.setQuantity("大盛り");
        activityLogMapper.insert(detailed);
        DailyRecord.Item curryOnScreen = recordService.all(loginUser.getId()).get(0).meals().get(0);
        assertThat(curryOnScreen.mealType()).isEqualTo("夕食");
        DailyRecord first = 保存する(loginUser, new DailyRecord(today, null,
                List.of(curryOnScreen, new DailyRecord.Item(null, "サラダ", 50)),
                List.of()));
        Long curryId = first.meals().get(0).id();

        // サラダを消し、カレーのカロリーを入れる。区分は画面に出ている値（夕食）をそのまま送り返す。
        DailyRecord second = 保存する(loginUser, new DailyRecord(today, null,
                List.of(new DailyRecord.Item(curryId, "カレーライス", 900, "夕食", null, null, null, null, null)),
                List.of()));

        assertThat(second.meals()).hasSize(1);
        ActivityLog curry = activityLogMapper.findByIdAndUser(loginUser.getId(), ActivityLog.KIND_MEAL, curryId);
        assertThat(curry.getTitle()).isEqualTo("カレーライス");
        assertThat(curry.getCalories()).isEqualTo(900);
        assertThat(curry.getMealType()).isEqualTo("夕食");
        assertThat(curry.getQuantity()).isEqualTo("大盛り");
    }

    @Test
    void 食事区分と栄養素を保存して読み戻せる() throws Exception {
        LocalDate today = LocalDate.now();
        DailyRecord saved = 保存する(loginUser, new DailyRecord(today, null,
                List.of(new DailyRecord.Item(null, "鶏むね肉のソテー", 320, "夕食", 31.5, 12.0, 4.2, 0.8, 1.3),
                        new DailyRecord.Item(null, "おにぎり", 180)),
                List.of(new DailyRecord.Item(null, "スクワット", 40))));

        DailyRecord.Item chicken = saved.meals().get(0);
        assertThat(chicken.mealType()).isEqualTo("夕食");
        assertThat(chicken.proteinG()).isEqualTo(31.5);
        assertThat(chicken.saltG()).isEqualTo(1.3);
        // 区分を選ばなかった食事は「区分なし」のまま（勝手に昼食にしない）。
        assertThat(saved.meals().get(1).mealType()).isNull();
        assertThat(saved.meals().get(1).proteinG()).isNull();

        // activity_log にも区分・栄養素が保存されている。
        ActivityLog row = activityLogMapper.findByIdAndUser(loginUser.getId(), ActivityLog.KIND_MEAL, chicken.id());
        assertThat(row.getMealType()).isEqualTo("夕食");
        assertThat(row.getCarbohydratesG()).isEqualTo(4.2);

        // 区分なしに戻し、栄養素も消せる。
        DailyRecord cleared = 保存する(loginUser, new DailyRecord(today, null,
                List.of(new DailyRecord.Item(chicken.id(), "鶏むね肉のソテー", 320)), saved.workouts()));
        assertThat(cleared.meals().get(0).mealType()).isNull();
        assertThat(cleared.meals().get(0).proteinG()).isNull();
    }

    @Test
    void 運動に食事区分や栄養素を送ったり栄養素が細かすぎたりすると400() throws Exception {
        LocalDate today = LocalDate.now();
        var workoutWithMealType = new DailyRecord(today, null, List.of(),
                List.of(new DailyRecord.Item(null, "腕立て伏せ", 30, "朝食", null, null, null, null, null)));
        var workoutWithNutrition = new DailyRecord(today, null, List.of(),
                List.of(new DailyRecord.Item(null, "腕立て伏せ", 30, null, 10.0, null, null, null, null)));
        var tooPrecise = new DailyRecord(today, null,
                List.of(new DailyRecord.Item(null, "卵", 80, "朝食", 6.15, null, null, null, null)), List.of());
        var unknownMealType = new DailyRecord(today, null,
                List.of(new DailyRecord.Item(null, "卵", 80, "夜食", null, null, null, null, null)), List.of());
        for (DailyRecord day : List.of(workoutWithMealType, workoutWithNutrition, tooPrecise, unknownMealType)) {
            mockMvc.perform(put("/api/records").with(user(loginUser)).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(day)))
                    .andExpect(status().isBadRequest());
        }
        assertThat(recordService.all(loginUser.getId())).isEmpty();
    }

    @Test
    void 体重を空にして保存するとその日の体重は消える() throws Exception {
        LocalDate today = LocalDate.now();
        保存する(loginUser, new DailyRecord(today, 70.0, List.of(), List.of()));
        DailyRecord cleared = 保存する(loginUser, new DailyRecord(today, null, List.of(), List.of()));

        assertThat(cleared.weight()).isNull();
        assertThat(weightLogService.onDate(loginUser.getId(), today)).isNull();
    }

    @Test
    void 歩数だけの日も保存でき零歩と未入力を区別して本人だけが読める() throws Exception {
        LocalDate today = LocalDate.now();
        DailyRecord saved = 保存する(loginUser,
                new DailyRecord(today, null, List.of(), List.of(), 6500));
        assertThat(saved.steps()).isEqualTo(6500);
        assertThat(recordService.all(loginUser.getId())).hasSize(1);
        mockMvc.perform(get("/api/records").with(user(loginUser)))
                .andExpect(jsonPath("$[0].steps").value(6500));
        assertThat(recordService.all(otherUser.getId())).isEmpty();

        保存する(otherUser, new DailyRecord(today, null, List.of(), List.of(), 9000));
        DailyRecord zero = 保存する(loginUser,
                new DailyRecord(today, null, List.of(), List.of(), 0));
        assertThat(zero.steps()).isZero();
        assertThat(recordService.all(loginUser.getId())).hasSize(1);
        assertThat(recordService.all(otherUser.getId()).getFirst().steps()).isEqualTo(9000);

        DailyRecord cleared = 保存する(loginUser,
                new DailyRecord(today, null, List.of(), List.of(), null));
        assertThat(cleared.steps()).isNull();
        assertThat(recordService.all(loginUser.getId())).isEmpty();
    }

    @Test
    void 歩数の上限下限を検証し不正な歩数では既存記録を変更しない() throws Exception {
        LocalDate today = LocalDate.now();
        保存する(loginUser, new DailyRecord(today, 68.0,
                List.of(new DailyRecord.Item(null, "おにぎり", 180)), List.of(), 8000));
        for (int invalid : new int[] { -1, 100001 }) {
            mockMvc.perform(put("/api/records").with(user(loginUser)).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(new DailyRecord(today, null, List.of(), List.of(), invalid))))
                    .andExpect(status().isBadRequest());
        }
        DailyRecord unchanged = recordService.all(loginUser.getId()).getFirst();
        assertThat(unchanged.steps()).isEqualTo(8000);
        assertThat(unchanged.weight()).isEqualTo(68.0);
        assertThat(unchanged.meals()).hasSize(1);
    }

    @Test
    void 小数や文字列の歩数を整数へ変換せず不正な入力として拒否する() throws Exception {
        for (String steps : List.of("1.5", "\"123\"", "2147483648")) {
            String body = "{\"date\":\"" + LocalDate.now()
                    + "\",\"weight\":null,\"meals\":[],\"workouts\":[],\"steps\":" + steps + "}";
            mockMvc.perform(put("/api/records").with(user(loginUser)).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        assertThat(recordService.all(loginUser.getId())).isEmpty();
    }

    @Test
    void 他人の行のidを送っても書き換えられない() throws Exception {
        LocalDate today = LocalDate.now();
        DailyRecord others = 保存する(otherUser, new DailyRecord(today, null,
                List.of(new DailyRecord.Item(null, "他人のごはん", 500)), List.of()));
        Long othersId = others.meals().get(0).id();

        mockMvc.perform(put("/api/records").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new DailyRecord(today, null,
                                List.of(new DailyRecord.Item(othersId, "乗っ取り", 1)), List.of()))))
                .andExpect(status().isConflict());

        assertThat(activityLogMapper.findByIdAndUser(otherUser.getId(), ActivityLog.KIND_MEAL, othersId).getTitle()).isEqualTo("他人のごはん");
        mockMvc.perform(get("/api/records").with(user(loginUser)))
                .andExpect(content().string(Matchers.not(Matchers.containsString("他人のごはん"))));
    }

    @Test
    void 不正な値とCSRFトークン無しは保存しない() throws Exception {
        String future = json(new DailyRecord(LocalDate.now().plusDays(1), null, List.of(), List.of()));
        mockMvc.perform(put("/api/records").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(future))
                .andExpect(status().isBadRequest());

        String tooHeavy = json(new DailyRecord(LocalDate.now(), 250.0, List.of(), List.of()));
        mockMvc.perform(put("/api/records").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(tooHeavy))
                .andExpect(status().isBadRequest());

        String ok = json(new DailyRecord(LocalDate.now(), 68.0, List.of(), List.of()));
        mockMvc.perform(put("/api/records").with(user(loginUser))
                        .contentType(MediaType.APPLICATION_JSON).content(ok))
                .andExpect(status().isForbidden());

        assertThat(recordService.all(loginUser.getId())).isEmpty();
    }

    @Test
    void モック中のチャットはサンプルを返す() throws Exception {
        mockMvc.perform(post("/api/meal-chat").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"今日のおすすめを教えて\",\"generateMenu\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sample").value(true))
                .andExpect(jsonPath("$.meal.breakfast").isNotEmpty());

        mockMvc.perform(post("/api/workout-chat").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"30分だけ\",\"generateMenu\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.training.length()").value(3));

        mockMvc.perform(post("/api/workout-chat").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"質問です\",\"generateMenu\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.training").doesNotExist());
    }

    @Test
    void チャットの入力が不正なら400() throws Exception {
        mockMvc.perform(post("/api/meal-chat").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"\",\"generateMenu\":false}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/meal-chat").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"" + "あ".repeat(1101) + "\",\"generateMenu\":false}"))
                .andExpect(status().isBadRequest());
        assertThat(chatHistoryService.list(loginUser.getId(), ChatExchange.TOPIC_MEAL)).isEmpty();
    }

    @Test
    void チャットの会話は保存され本人にだけ見え次の相談の文脈になる() throws Exception {
        mockMvc.perform(post("/api/meal-chat").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"鶏むね肉で何か作りたい\",\"generateMenu\":false}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/workout-chat").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"膝が痛い\",\"generateMenu\":false}"))
                .andExpect(status().isOk());

        // 食事と運動は別々の会話として残る。モックの返答にはサンプルの印が付く。
        mockMvc.perform(get("/api/meal-chat/history").with(user(loginUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].message").value("鶏むね肉で何か作りたい"))
                .andExpect(jsonPath("$[0].reply").isNotEmpty())
                .andExpect(jsonPath("$[0].sample").value(true));
        mockMvc.perform(get("/api/workout-chat/history").with(user(loginUser)))
                .andExpect(jsonPath("$[0].message").value("膝が痛い"));
        mockMvc.perform(get("/api/meal-chat/history").with(user(otherUser)))
                .andExpect(jsonPath("$.length()").value(0));

        // メニュー作成の返答は献立も残り、開き直したときに参考動画を探せる。
        mockMvc.perform(post("/api/meal-chat").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"今日のおすすめ\",\"generateMenu\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/meal-chat/history").with(user(loginUser)))
                .andExpect(jsonPath("$[0].meal").doesNotExist())
                .andExpect(jsonPath("$[1].meal.breakfast").isNotEmpty())
                .andExpect(jsonPath("$[1].meal.dinner").isNotEmpty());

        // 次の相談で AI に渡す文脈は、DB の直近の会話（相談→返答の順）。
        List<ChatRequest.Message> context = chatHistoryService.context(loginUser.getId(), ChatExchange.TOPIC_MEAL);
        assertThat(context).extracting(ChatRequest.Message::role).containsExactly("user", "assistant", "user", "assistant");
        assertThat(context.get(0).text()).isEqualTo("鶏むね肉で何か作りたい");
    }

    @Test
    void AIに渡す文脈は直近の数往復だけで画面には新しい会話まで古い順に出る() {
        for (int i = 1; i <= ChatHistoryService.CONTEXT_LIMIT + 2; i++) {
            chatHistoryService.save(loginUser.getId(), ChatExchange.TOPIC_WORKOUT, "相談" + i, "返答" + i, false, null);
        }
        List<ChatRequest.Message> context = chatHistoryService.context(loginUser.getId(), ChatExchange.TOPIC_WORKOUT);
        assertThat(context).hasSize(ChatHistoryService.CONTEXT_LIMIT * 2);
        assertThat(context.get(0).text()).isEqualTo("相談3");
        assertThat(context.getLast().text()).isEqualTo("返答" + (ChatHistoryService.CONTEXT_LIMIT + 2));

        assertThat(chatHistoryService.list(loginUser.getId(), ChatExchange.TOPIC_WORKOUT))
                .extracting(ChatHistoryService.Item::message)
                .startsWith("相談1")
                .endsWith("相談" + (ChatHistoryService.CONTEXT_LIMIT + 2));
    }

    @Test
    void モック中のカロリー推定は手入力を案内する() throws Exception {
        mockMvc.perform(post("/api/calorie-estimate").with(user(loginUser)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"meal\",\"description\":\"おにぎり1個\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value(Matchers.containsString("手入力")));
    }

    @Test
    void CSRFトークンを取れる() throws Exception {
        mockMvc.perform(get("/api/csrf").with(user(loginUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.headerName").value("X-CSRF-TOKEN"));
    }

    @Test
    void 未ログインではAPIを使えない() throws Exception {
        mockMvc.perform(get("/api/records"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/dashboard"))
                .andExpect(redirectedUrl("/login"));
    }
}

