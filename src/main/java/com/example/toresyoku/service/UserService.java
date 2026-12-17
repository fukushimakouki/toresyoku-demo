package com.example.toresyoku.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.toresyoku.dto.SignupForm;
import com.example.toresyoku.entity.Profile;
import com.example.toresyoku.entity.User;
import com.example.toresyoku.mapper.ProfileMapper;
import com.example.toresyoku.mapper.UserMapper;

/** ユーザーの登録。パスワードのハッシュ化はここだけで行う。 */
@Service
public class UserService {

    private final UserMapper userMapper;
    private final ProfileMapper profileMapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserMapper userMapper, ProfileMapper profileMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.profileMapper = profileMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public boolean isLoginIdTaken(String loginId) {
        return userMapper.existsByLoginId(loginId);
    }

    /**
     * 新規登録する。ログインIDの重複は呼ぶ側で {@link #isLoginIdTaken} を見て弾く前提だが、
     * すり抜けた場合は DB の一意制約で例外になる（同時登録された場合など）。
     */
    @Transactional
    public User register(SignupForm form) {
        User user = new User();
        user.setLoginId(form.getLoginId());
        String displayName = form.getDisplayName();
        user.setDisplayName(displayName == null || displayName.isBlank() ? form.getLoginId() : displayName.strip());
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        userMapper.insert(user);

        // アカウントと初期プロフィールを同じトランザクションで保存する。
        Profile profile = new Profile();
        profile.setUserId(user.getId());
        profile.setAge(form.getAge());
        profile.setHeightCm(form.getHeightCm());
        profile.setGender(form.getGender());
        profile.setActivityLevel(form.getActivityLevel());
        profile.setEnvironment(form.getEnvironment());
        profile.setAllergy(form.getAllergy() == null ? "" : form.getAllergy().strip());
        profile.setGoal(form.getGoal() == null ? "" : form.getGoal());
        profile.setTargetWeightKg(form.getTargetWeightKg());
        profile.setTargetDate(form.getTargetDate());
        profile.setTargetCalories(form.getTargetCalories());
        profileMapper.insertForSignup(profile);
        return user;
    }
}

