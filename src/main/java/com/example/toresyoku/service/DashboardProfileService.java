package com.example.toresyoku.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.toresyoku.dto.DashboardProfileSettings;
import com.example.toresyoku.entity.Profile;
import com.example.toresyoku.entity.User;
import com.example.toresyoku.mapper.ProfileMapper;
import com.example.toresyoku.mapper.UserMapper;

/** 表示名とプロフィールを本人の1つのトランザクションで保存する。 */
@Service
public class DashboardProfileService {
    private final UserMapper userMapper;
    private final ProfileMapper profileMapper;

    public DashboardProfileService(UserMapper userMapper, ProfileMapper profileMapper) {
        this.userMapper = userMapper;
        this.profileMapper = profileMapper;
    }

    @Transactional(readOnly = true)
    public DashboardProfileSettings find(Long userId) {
        User user = userMapper.findById(userId);
        Profile profile = requireProfile(userId);
        if (user == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "アカウントが見つかりません");
        return DashboardProfileSettings.of(user, profile);
    }

    @Transactional
    public DashboardProfileSettings save(Long userId, DashboardProfileSettings settings) {
        userMapper.lockById(userId);
        Profile profile = requireProfile(userId);
        profile.setHeightCm(settings.heightCm());
        profile.setAge(settings.age());
        profile.setGender(settings.gender());
        profile.setGoal(settings.goal());
        profile.setEnvironment(settings.environment());
        profile.setActivityLevel(settings.activityLevel());
        profile.setAllergy(settings.allergy() == null ? "" : settings.allergy().strip());
        profile.setTargetWeightKg(settings.targetWeightKg());
        profile.setTargetDate(settings.targetDate());
        profile.setTargetCalories(settings.targetCalories());
        profileMapper.updateAllDashboardSettings(profile);
        userMapper.updateDisplayName(userId, settings.displayName().strip());
        return DashboardProfileSettings.of(userMapper.findById(userId), profile);
    }

    private Profile requireProfile(Long userId) {
        Profile profile = profileMapper.findByUserId(userId);
        if (profile == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "先にプロフィールを登録してください");
        }
        return profile;
    }
}

