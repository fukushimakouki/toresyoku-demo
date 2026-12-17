package com.example.toresyoku.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import com.example.toresyoku.security.LoginUser;

/** トップ（`/`）。画面は持たず、ログイン状態に応じてダッシュボードかログイン画面へ送る。 */
@Controller
public class HomeController {

    @GetMapping("/")
    public String root(@AuthenticationPrincipal LoginUser loginUser) {
        return loginUser != null ? "redirect:/dashboard" : "redirect:/login";
    }
}

