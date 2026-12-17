package com.example.toresyoku.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.example.toresyoku.security.LoginUser;
import com.example.toresyoku.service.GeminiService;

/**
 * 全画面で使う値をまとめて渡す。
 *
 * <p>ログイン中のユーザーをここで渡しているので、テンプレートは `${loginUser}` を見るだけで
 * ヘッダーの出し分けができる（Thymeleaf の Spring Security 拡張は入れていない）。
 *
 * <p>選択肢の3つは、プロフィール画面とプロンプトの両方で使うので1か所にまとめている。
 */
@ControllerAdvice
public class GlobalModelAdvice {

    private final GeminiService geminiService;

    public GlobalModelAdvice(GeminiService geminiService) {
        this.geminiService = geminiService;
    }

    @ModelAttribute("loginUser")
    LoginUser loginUser(@AuthenticationPrincipal LoginUser loginUser) {
        return loginUser;
    }

    /** 最後の AI 呼び出しが失敗していたら true。上部メニューの「AI接続」に印を付ける。 */
    @ModelAttribute("aiAlert")
    boolean aiAlert() {
        var latest = geminiService.callLog().latest();
        return latest != null && !latest.ok();
    }

    @ModelAttribute("genders")
    List<String> genders() {
        return List.of("男性", "女性", "回答しない");
    }

    @ModelAttribute("goals")
    List<String> goals() {
        return List.of("体を絞りたい", "筋肉をつけたい", "体重を増やしたい", "健康を維持したい");
    }

    @ModelAttribute("environments")
    List<String> environments() {
        return List.of("自宅（自重トレのみ）", "自宅（ダンベルあり）", "ジムに通える", "外を走れる");
    }
}

