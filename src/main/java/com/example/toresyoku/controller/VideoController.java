package com.example.toresyoku.controller;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.example.toresyoku.service.YoutubeVideoService;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 献立・種目の参考動画を探す API。提案の結果・履歴の詳細・ダッシュボード・チャットの
 * 「参考動画を探す」ボタンから呼ぶ（static/js/suggestion-videos.js）。
 *
 * <p>ログインが要る（ログインしていない人に YouTube の無料枠を使わせない）。POST なので CSRF トークンも要る。
 */
@RestController
public class VideoController {

    private final YoutubeVideoService youtubeVideoService;

    public VideoController(YoutubeVideoService youtubeVideoService) {
        this.youtubeVideoService = youtubeVideoService;
    }

    public record Request(
            @NotBlank @Pattern(regexp = "meal|workout") String kind,
            @NotBlank @Size(max = 160) String query) {
    }

    @PostMapping("/api/youtube-videos")
    public YoutubeVideoService.Result find(@Validated @RequestBody Request request) {
        return youtubeVideoService.find(request.kind(), request.query());
    }
}

