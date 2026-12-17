package com.example.toresyoku.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.toresyoku.entity.ChatMenuCheck;

/** `chat_menu_check` テーブルへの SQL。実体は resources/mapper/ChatMenuCheckMapper.xml。 */
@Mapper
public interface ChatMenuCheckMapper {

    /** 提案1件分の実施チェックを一括登録・更新する（MySQL / MariaDB の ON DUPLICATE KEY UPDATE）。 */
    int upsertAll(@Param("rows") List<ChatMenuCheck> rows);

    /** 指定した提案 ID 群にぶら下がる本人の実施チェック一覧。 */
    List<ChatMenuCheck> findByExchangeIds(
            @Param("userId") Long userId,
            @Param("exchangeIds") List<Long> exchangeIds);

    /** 本人の全実施チェック一覧（達成率の集計用）。 */
    List<ChatMenuCheck> findAllByUser(@Param("userId") Long userId);
}

