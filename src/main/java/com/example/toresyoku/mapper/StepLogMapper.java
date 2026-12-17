package com.example.toresyoku.mapper;

import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.toresyoku.entity.StepLog;

/** daily_step_log。どの操作もログイン中のユーザーIDで絞り込む。 */
@Mapper
public interface StepLogMapper {

    int upsert(@Param("userId") Long userId, @Param("loggedOn") LocalDate loggedOn,
            @Param("steps") Integer steps);

    List<StepLog> findAll(@Param("userId") Long userId);

    StepLog findByDate(@Param("userId") Long userId, @Param("loggedOn") LocalDate loggedOn);

    int deleteByUserAndDate(@Param("userId") Long userId, @Param("loggedOn") LocalDate loggedOn);
}

