package com.example.toresyoku.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 廃止した古い画面の URL。ブックマークや古いリンクから来た人をダッシュボードへ送る。
 *
 * <p>提案フォーム・提案結果・提案履歴・記録・体重・プロフィールは、2026-11 にダッシュボードへ一本化して画面を消した。
 * 同じことはダッシュボードの記録画面・チャット・プロフィールでできる。
 */
@Controller
public class LegacyRedirectController {

    @GetMapping({ "/home", "/suggest", "/history", "/history/**", "/records", "/logs/**", "/weight", "/profile" })
    public String toDashboard() {
        return "redirect:/dashboard";
    }
}

