package com.example.toresyoku.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.toresyoku.entity.VideoCache;

/** `video_cache` テーブルへの SQL。実体は resources/mapper/VideoCacheMapper.xml。 */
@Mapper
public interface VideoCacheMapper {

    VideoCache find(@Param("kind") String kind, @Param("query") String query);

    /** 無ければ挿入、有れば上書き（fetched_at も今にする）。 */
    int upsert(VideoCache row);
}

