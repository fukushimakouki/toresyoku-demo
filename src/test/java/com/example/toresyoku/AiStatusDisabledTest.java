package com.example.toresyoku;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@code toresyoku.ai-status.enabled=false} のとき、開発者向けの /ai-status が無効（404）になることの確認。
 */
@SpringBootTest(properties = {
        "toresyoku.ai-status.enabled=false",
        "gemini.mock=true",
        "gemini.api-key=",
        "anthropic.api-key="
})
@AutoConfigureMockMvc
class AiStatusDisabledTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void 無効設定のときはログイン中でも404になる() throws Exception {
        mockMvc.perform(get("/ai-status").with(user("tester")))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/ai-status/check").with(user("tester")).with(csrf()))
                .andExpect(status().isNotFound());
    }
}

