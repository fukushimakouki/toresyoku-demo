package com.example.toresyoku;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.example.toresyoku.entity.Profile;
import com.example.toresyoku.entity.User;
import com.example.toresyoku.entity.VideoCache;
import com.example.toresyoku.mapper.ProfileMapper;
import com.example.toresyoku.mapper.UserMapper;
import com.example.toresyoku.mapper.VideoCacheMapper;
import com.example.toresyoku.security.LoginUser;
import com.example.toresyoku.support.Databases;

/**
 * 参考動画の API（POST /api/youtube-videos）と、提案の画面に出る参考動画欄。
 *
 * <p>YouTube の API キーは空にして、本物の YouTube は呼ばない（確認済みの参考動画だけが返る）。
 */
@SpringBootTest(properties = {"gemini.mock=true", "youtube.api-key="})
@AutoConfigureMockMvc
@Transactional
class VideoTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private VideoCacheMapper videoCacheMapper;

    @Autowired
    private ProfileMapper profileMapper;

    private LoginUser loginUser;

    @BeforeAll
    static void requireDatabase() {
        Databases.assumeRunning();
    }

    @BeforeEach
    void ユーザーを用意する() {
        User user = new User();
        user.setLoginId("video_" + System.nanoTime());
        user.setDisplayName("テスト八郎");
        user.setPasswordHash("$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummyhash");
        userMapper.insert(user);
        loginUser = new LoginUser(user);
    }

    private org.springframework.test.web.servlet.ResultActions 探す(String body) throws Exception {
        return mockMvc.perform(post("/api/youtube-videos").with(user(loginUser)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Test
    void 確認済みの参考動画を返す() throws Exception {
        探す("{\"kind\":\"workout\",\"query\":\"スクワット\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("reference"))
                .andExpect(jsonPath("$.videos[0].id").value("zSLVXnpVOHQ"));
        探す("{\"kind\":\"meal\",\"query\":\"知らない料理\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("unavailable"))
                .andExpect(jsonPath("$.videos.length()").value(0));
    }

    @Test
    void 種類や長さがおかしければ400でログインしていなければ使えない() throws Exception {
        探す("{\"kind\":\"snack\",\"query\":\"おにぎり\"}").andExpect(status().isBadRequest());
        探す("{\"kind\":\"meal\",\"query\":\"\"}").andExpect(status().isBadRequest());
        探す("{\"kind\":\"meal\",\"query\":\"" + "あ".repeat(161) + "\"}").andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/youtube-videos").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"meal\",\"query\":\"おにぎり\"}"))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotEqualTo(200));
        mockMvc.perform(post("/api/youtube-videos").with(user(loginUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"meal\",\"query\":\"おにぎり\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void 検索結果の保存と上書きができる() {
        VideoCache row = new VideoCache();
        row.setKind("meal");
        row.setQuery("テスト用の献立_" + System.nanoTime());
        videoCacheMapper.upsert(row);
        assertThat(videoCacheMapper.find("meal", row.getQuery()).getVideoId()).isNull();

        row.setVideoId("abcdefghijk");
        row.setTitle("タイトル");
        row.setChannel("チャンネル");
        row.setViewCount(123L);
        videoCacheMapper.upsert(row);
        VideoCache saved = videoCacheMapper.find("meal", row.getQuery());
        assertThat(saved.getVideoId()).isEqualTo("abcdefghijk");
        assertThat(saved.getViewCount()).isEqualTo(123L);
        assertThat(saved.getFetchedAt()).isNotNull();
    }

    @Test
    void ダッシュボードには参考動画のスクリプトとCSRFトークンが出る() throws Exception {
        // ダッシュボードを開くため、先にプロフィールを登録する。
        Profile profile = new Profile();
        profile.setUserId(loginUser.getId());
        profile.setHeightCm(172);
        profile.setAge(19);
        profile.setGender("男性");
        profile.setGoal("体を絞りたい");
        profile.setEnvironment("自宅（自重トレのみ）");
        profile.setAllergy("");
        profileMapper.upsert(profile);
        String html = mockMvc.perform(get("/dashboard").with(user(loginUser)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("name=\"youtube-videos-url\"", "/js/suggestion-videos.js",
                "/js/dashboard/app.js", "name=\"_csrf\"", "name=\"_csrf_header\"");
    }
}

