package com.example.toresyoku.mapper;

import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.toresyoku.entity.ActivityLog;

/**
 * `activity_log` テーブルへの SQL。実体は resources/mapper/ActivityLogMapper.xml。
 *
 * <p>どのメソッドも user_id を条件に入れている。URL の id を書き換えても他人の記録には触れない。
 */
@Mapper
public interface ActivityLogMapper {

    /** 登録。採番された id は引数の row にセットされる。 */
    int insert(ActivityLog row);

    /** 更新。他人の行や種類違いの行なら 0 を返す。 */
    int update(ActivityLog row);

    /** ダッシュボードで直したとき用。名前・カロリー・食事区分・栄養素だけ書き換え、量・時間などの詳細は残す。 */
    int updateFromDashboard(ActivityLog row);

    int delete(@Param("userId") Long userId, @Param("kind") String kind, @Param("id") Long id);

    ActivityLog findByIdAndUser(@Param("userId") Long userId, @Param("kind") String kind, @Param("id") Long id);

    /** 期間内の記録。新しい日付から、最大 limit 件。一覧用。 */
    List<ActivityLog> findByRange(
            @Param("userId") Long userId,
            @Param("kind") String kind,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            @Param("limit") int limit);

    /** 全期間の記録。古い日付から。ダッシュボードのカレンダー用で、食事・運動の両方を返す。 */
    List<ActivityLog> findAllByUser(@Param("userId") Long userId);

    /** その日の食事か運動の id。ダッシュボードの保存で、消された行を見つけるのに使う。 */
    List<Long> findIdsByDate(
            @Param("userId") Long userId,
            @Param("kind") String kind,
            @Param("recordedOn") LocalDate recordedOn);
}

