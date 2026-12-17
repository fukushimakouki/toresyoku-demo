package com.example.toresyoku.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.toresyoku.entity.Profile;

/** `profile` テーブルへの SQL。実体は resources/mapper/ProfileMapper.xml。 */
@Mapper
public interface ProfileMapper {

    /** まだ登録していなければ null。 */
    Profile findByUserId(@Param("userId") Long userId);

    /** 新規登録時のプロフィール。任意の目標カロリーもまとめて保存する。 */
    int insertForSignup(Profile profile);

    /** 無ければ挿入、有れば更新。画面は「登録」と「編集」を区別しないのでこれ1つで足りる。 */
    int upsert(Profile profile);

    /** 登録情報・目標・日常活動の設定をまとめて更新する。 */
    int updateAllDashboardSettings(Profile profile);

    /** ダッシュボードのプロフィール欄で扱う項目を変える。プロフィール未登録なら 0 を返す。 */
    int updateDashboardSettings(
            @Param("userId") Long userId,
            @Param("heightCm") Integer heightCm,
            @Param("targetWeightKg") Double targetWeightKg,
            @Param("targetCalories") Integer targetCalories,
            @Param("activityLevel") String activityLevel);
}

