package com.example.toresyoku.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.toresyoku.dto.DashboardProfileSettings;
import com.example.toresyoku.security.LoginUser;
import com.example.toresyoku.service.DashboardProfileService;

/** 認証済みの本人に限定した、プロフィール全項目の取得・更新。 */
@RestController
@RequestMapping("/api/dashboard-profile")
public class DashboardProfileController {
    private final DashboardProfileService profileService;

    public DashboardProfileController(DashboardProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    public ResponseEntity<DashboardProfileSettings> get(@AuthenticationPrincipal LoginUser loginUser) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(profileService.find(loginUser.getId()));
    }

    @PutMapping
    public DashboardProfileSettings save(@AuthenticationPrincipal LoginUser loginUser,
            @Validated @RequestBody DashboardProfileSettings settings) {
        DashboardProfileSettings saved = profileService.save(loginUser.getId(), settings);
        loginUser.updateDisplayName(saved.displayName());
        return saved;
    }
}

