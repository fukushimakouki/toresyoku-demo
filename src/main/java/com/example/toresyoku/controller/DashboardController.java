package com.example.toresyoku.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.example.toresyoku.entity.Profile;
import com.example.toresyoku.security.LoginUser;
import com.example.toresyoku.service.DashboardProfileService;
import com.example.toresyoku.service.ProfileService;

/**
 * ダッシュボード（ログイン後のメイン画面）。
 *
 * <p>カレンダー・体重グラフ・食事と運動の記録・AIチャットを1画面にまとめている。
 * 画面の中身は JavaScript で動き、記録の読み書きは {@link DashboardApiController}、
 * プロフィール更新は {@link DashboardProfileController} で行う。
 */
@Controller
public class DashboardController {

    private final ProfileService profileService;
    private final DashboardProfileService dashboardProfileService;

    public DashboardController(
            ProfileService profileService,
            DashboardProfileService dashboardProfileService) {
        this.profileService = profileService;
        this.dashboardProfileService = dashboardProfileService;
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal LoginUser loginUser, Model model) {
        Profile profile = profileService.find(loginUser.getId());
        if (profile == null) {
            // 新規登録でプロフィールも同時に作るので、通常は起きない。古いアカウントなどで欠けていたら案内を出す。
            return "redirect:/login?noProfile";
        }

        // テーマカラーをブラウザーに保存するときの、アカウントごとのキーに使う。
        model.addAttribute("accountId", loginUser.getId());
        model.addAttribute("dashboardProfile", dashboardProfileService.find(loginUser.getId()));
        return "dashboard";
    }
}


