package com.example.toresyoku.service;

import org.springframework.stereotype.Service;

import com.example.toresyoku.entity.Profile;
import com.example.toresyoku.mapper.ProfileMapper;

/** プロフィールの取得。更新は {@link DashboardProfileService} に一本化している。 */
@Service
public class ProfileService {

    private final ProfileMapper profileMapper;

    public ProfileService(ProfileMapper profileMapper) {
        this.profileMapper = profileMapper;
    }

    /** まだ登録していなければ null。 */
    public Profile find(Long userId) {
        return profileMapper.findByUserId(userId);
    }
}

