package com.example.toresyoku.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.toresyoku.entity.ChatExchange;

/** `chat_exchange` テーブルへの SQL。実体は resources/mapper/ChatExchangeMapper.xml。 */
@Mapper
public interface ChatExchangeMapper {

    /** 登録。採番された id は引数の row にセットされる。 */
    int insert(ChatExchange row);

    /** 本人の、その話題の会話のうち新しいものから limit 件。新しい順。 */
    List<ChatExchange> findLatest(
            @Param("userId") Long userId,
            @Param("topic") String topic,
            @Param("limit") int limit);

    /** 本人の会話1件を ID で取得する（他人の ID なら null）。 */
    ChatExchange findByIdAndUser(
            @Param("id") Long id,
            @Param("userId") Long userId);

    /** 本人の、メニュー付き提案（menu_json IS NOT NULL）の新しい順 limit 件。 */
    List<ChatExchange> findLatestWithMenu(
            @Param("userId") Long userId,
            @Param("limit") int limit);

    /** 本人の、メニュー付き提案（menu_json IS NOT NULL）の全件。新しい順。 */
    List<ChatExchange> findAllWithMenu(@Param("userId") Long userId);
}

