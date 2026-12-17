package com.example.toresyoku.mapper;

import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.toresyoku.entity.WeightLog;

/** `weight_log` テーブルへの SQL。実体は resources/mapper/WeightLogMapper.xml。 */
@Mapper
public interface WeightLogMapper {

    /** その日の記録が無ければ挿入、有れば上書き。1日1件に保つ。 */
    int upsert(
            @Param("userId") Long userId,
            @Param("loggedOn") LocalDate loggedOn,
            @Param("weightKg") Double weightKg);

    /** 一番新しい記録。無ければ null。提案フォームの初期値に使う。 */
    WeightLog findLatest(@Param("userId") Long userId);

    /** 古い順に最大 limit 件。グラフは左から右へ時間が進むのでこの順で返す。 */
    List<WeightLog> findRecent(@Param("userId") Long userId, @Param("limit") int limit);

    /** 全期間を古い順に。ダッシュボード用。 */
    List<WeightLog> findAll(@Param("userId") Long userId);

    /** その日の記録。無ければ null。 */
    WeightLog findByDate(@Param("userId") Long userId, @Param("loggedOn") LocalDate loggedOn);

    int deleteByUserAndDate(@Param("userId") Long userId, @Param("loggedOn") LocalDate loggedOn);
}

