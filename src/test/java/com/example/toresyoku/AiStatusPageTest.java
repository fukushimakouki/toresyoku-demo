package com.example.toresyoku;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import com.example.toresyoku.service.AiCallLog;
import com.example.toresyoku.service.GeminiException.Reason;

/**
 * AI接続の状況（/ai-status）。DB は使わない。
 * 手元の secrets.properties に本物のキーがあっても Gemini / Claude を呼ばないよう、キーは空にしておく。
 */
@SpringBootTest(properties = {"toresyoku.ai-status.enabled=true", "gemini.mock=true", "gemini.api-key=", "anthropic.api-key="})
@AutoConfigureMockMvc
class AiStatusPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void ログインしていないと見られない() throws Exception {
        mockMvc.perform(get("/ai-status"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void モック中であることと原因の見方が出る() throws Exception {
        mockMvc.perform(get("/ai-status").with(user("tester")))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("モック中")))
                .andExpect(content().string(Matchers.containsString("gemini.mock=true")))
                .andExpect(content().string(Matchers.containsString("APIが使えない：利用上限に達した")))
                .andExpect(content().string(Matchers.containsString("通信・混雑：応答が時間切れ")));
    }

    @Test
    void キーが無いと接続テストでAPIキー未設定と分かる() throws Exception {
        var result = mockMvc.perform(post("/ai-status/check").with(user("tester")).with(csrf()))
                .andExpect(redirectedUrl("/ai-status"))
                .andReturn();

        @SuppressWarnings("unchecked")
        var checks = (List<AiCallLog.Entry>) result.getFlashMap().get("checkResults");
        assertThat(checks).isNotEmpty().allSatisfy(entry -> assertThat(entry.reason()).isEqualTo(Reason.NO_KEY));

        // 接続テストの結果が原因付きで画面に出る。
        mockMvc.perform(get("/ai-status").with(user("tester")).flashAttrs(result.getFlashMap()))
                .andExpect(content().string(Matchers.containsString("APIが使えない：APIキーが未設定")));
    }
}

