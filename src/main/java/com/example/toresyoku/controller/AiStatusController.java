package com.example.toresyoku.controller;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.toresyoku.service.GeminiException;
import com.example.toresyoku.service.GeminiService;

/**
 * AI（Gemini）につながっているかを確かめる開発者向け画面。
 *
 * <p>設定（モックか・キーがあるか・モデル名）、直近の呼び出し結果、接続テストの結果を出す。
 * 失敗は「APIが使えない／通信・混雑／AIの返答／その他」に分けて色で見分けられるようにしている。
 * {@code toresyoku.ai-status.enabled=false} にするとこの画面自体が無効（404）になる。
 */
@Controller
@ConditionalOnProperty(name = "toresyoku.ai-status.enabled", havingValue = "true", matchIfMissing = true)
public class AiStatusController {

    private final GeminiService geminiService;

    public AiStatusController(GeminiService geminiService) {
        this.geminiService = geminiService;
    }

    @GetMapping("/ai-status")
    public String show(Model model) {
        model.addAttribute("settings", geminiService.settings());
        model.addAttribute("usingMock", geminiService.isUsingMock());
        model.addAttribute("entries", geminiService.callLog().recent());
        model.addAttribute("reasons", GeminiException.Reason.values());
        return "ai-status";
    }

    @PostMapping("/ai-status/check")
    public String check(RedirectAttributes redirect) {
        redirect.addFlashAttribute("checkResults", geminiService.checkConnection());
        return "redirect:/ai-status";
    }
}

