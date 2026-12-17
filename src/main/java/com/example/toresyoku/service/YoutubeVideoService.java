package com.example.toresyoku.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.HtmlUtils;

import com.example.toresyoku.entity.VideoCache;
import com.example.toresyoku.mapper.VideoCacheMapper;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 献立・運動の参考動画を1本探す（isonaga ブランチの YouTube 動画提案と動画ガイドを1つにまとめたもの）。
 *
 * <p>AI には動画の URL を作らせない（実在しない URL を作ることがあるため）。探す順番は次のとおり。
 * <ol>
 *   <li>7日以内に調べた結果（video_cache 表）。YouTube の検索は無料枠が1日100回ほどしかないので、
 *       同じ献立・種目では API を呼ばない</li>
 *   <li>YouTube Data API の検索。関連度の高い上位10本のうち、再生回数が一番多い公開・埋め込み可の動画</li>
 *   <li>確認済みの参考動画（{@link #REFERENCES}。API キーが無い・API が使えないとき用）</li>
 *   <li>どれも無ければ空。画面には YouTube の検索リンクだけ出す</li>
 * </ol>
 */
@Service
public class YoutubeVideoService {

    private static final Logger log = LoggerFactory.getLogger(YoutubeVideoService.class);

    public static final String KIND_MEAL = "meal";
    public static final String KIND_WORKOUT = "workout";

    /** 調べた結果を使い回す期間。動画が消されたり非公開になったりするので、ずっとは使わない。 */
    static final Duration CACHE_DAYS = Duration.ofDays(7);

    /**
     * @param viewCount 再生回数。確認済みの参考動画では分からないので -1
     */
    public record Video(String id, String title, String channel, long viewCount) {
    }

    /**
     * @param source youtube（検索で見つけた）/ reference（確認済みの参考動画）/ unavailable（無し）
     */
    public record Result(List<Video> videos, String source) {
    }

    /** 確認済みの参考動画。2026-10-07 に YouTube oEmbed でタイトル・投稿者・公開されていることを確認。 */
    private record Reference(String kind, List<String> keywords, Video video) {

        boolean matches(String kind, String query) {
            if (!this.kind.equals(kind)) {
                return false;
            }
            if (KIND_WORKOUT.equals(kind)) {
                // 種目は名前が完全に一致するときだけ（「バーベルスクワット」に自重の動画を出さない）。
                return keywords.contains(query.replaceAll("[\\s　]", ""));
            }
            // 献立は「鶏むね肉のソテーと玄米」のように組み合わせで来るので、キーワードを全部含めば使う。
            // 「鶏むね|鶏胸」は、どちらか一方を含めばよい。
            return keywords.stream().allMatch(keyword ->
                    Arrays.stream(keyword.split("\\|")).anyMatch(query::contains));
        }
    }

    private static final List<Reference> REFERENCES = List.of(
            new Reference(KIND_WORKOUT, List.of("スクワット", "自重スクワット", "ノーマルスクワット"),
                    new Video("zSLVXnpVOHQ", "【脚痩せ】スクワットの正しいやり方。ダイエット効果を上げるフォームを徹底解説",
                            "MELOS -メロス-", -1)),
            new Reference(KIND_WORKOUT, List.of("膝つき腕立て伏せ", "膝付き腕立て伏せ", "膝つきプッシュアップ", "ニープッシュアップ"),
                    new Video("89FlDLyjAdY", "腕立て伏せができない人＆筋トレ初心者におすすめ「膝つき腕立て伏せ(プッシュアップ)」",
                            "MELOS -メロス-", -1)),
            new Reference(KIND_WORKOUT, List.of("プランク", "フロントプランク"),
                    new Video("iYKrpHYpEvw", "【体幹を鍛える！】「プランク」の正しいやり方とその効果",
                            "MELOS -メロス-", -1)),
            new Reference(KIND_MEAL, List.of("オートミール", "雑炊", "卵"),
                    new Video("ZFlgLYLXeo8", "【オートミール 卵雑炊】めんつゆでパパッと完成！レンジで簡単！ダイエット中にも！",
                            "macaroni | マカロニ", -1)),
            // 上から順に見るので、ソテーの方を先に置く。
            new Reference(KIND_MEAL, List.of("鶏むね|鶏胸", "ソテー"),
                    new Video("2MLQYuzSzOU", "大原千鶴の鶏むね肉が「〇〇〇〇」で絶品に！",
                            "ヒガシマル醤油 公式チャンネル", -1)),
            new Reference(KIND_MEAL, List.of("鶏むね|鶏胸"),
                    new Video("1unpJusyFBk", "【節約おかずに】鶏むね肉を使ったメインおかずレシピ 3選",
                            "Kurashiru [クラシル]", -1)));

    private static final Set<String> KINDS = Set.of(KIND_MEAL, KIND_WORKOUT);

    private final ObjectMapper objectMapper;
    private final VideoCacheMapper videoCacheMapper;
    private final String apiKey;
    private final RestClient client;

    /** API が失敗した後、しばらく呼ばずに参考動画で返す。全ての献立で待たされないように。 */
    private volatile Instant retryAfter = Instant.MIN;

    @Autowired
    public YoutubeVideoService(
            ObjectMapper objectMapper,
            VideoCacheMapper videoCacheMapper,
            @Value("${youtube.api-key:}") String apiKey) {
        this(objectMapper, videoCacheMapper, apiKey, defaultClient());
    }

    /** テスト用。RestClient.Builder を差し替えて、本物の YouTube を呼ばずに確かめる。 */
    YoutubeVideoService(
            ObjectMapper objectMapper, VideoCacheMapper videoCacheMapper, String apiKey, RestClient.Builder builder) {
        this.objectMapper = objectMapper;
        this.videoCacheMapper = videoCacheMapper;
        this.apiKey = apiKey == null ? "" : apiKey.strip();
        this.client = builder.baseUrl("https://www.googleapis.com/youtube/v3").build();
    }

    private static RestClient.Builder defaultClient() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(4));
        return RestClient.builder().requestFactory(factory);
    }

    /** 同時に何件呼ばれても、ほかの検索を待たせない（API の通信中にロックを持たない）。 */
    public Result find(String kind, String menu) {
        if (!KINDS.contains(kind)) {
            throw new IllegalArgumentException("kind は meal か workout: " + kind);
        }
        String query = normalize(menu);
        if (query.isEmpty()) {
            return unavailable();
        }

        VideoCache cached = videoCacheMapper.find(kind, query);
        if (cached != null && cached.getFetchedAt().isAfter(LocalDateTime.now().minus(CACHE_DAYS))) {
            return cached.getVideoId() == null ? reference(kind, query)
                    : new Result(List.of(new Video(cached.getVideoId(), cached.getTitle(), cached.getChannel(),
                            cached.getViewCount() == null ? -1 : cached.getViewCount())), "youtube");
        }
        if (apiKey.isEmpty() || Instant.now().isBefore(retryAfter)) {
            return reference(kind, query);
        }

        Video found;
        try {
            found = search(kind, query);
        } catch (RuntimeException e) {
            // キー・割当量・通信の障害で提案やチャットを失敗させない。API キーを含みうるので例外の中身は出さない。
            boolean quota = e instanceof RestClientResponseException r
                    && (r.getStatusCode().isSameCodeAs(HttpStatus.FORBIDDEN)
                            || r.getStatusCode().isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS));
            retryAfter = Instant.now().plus(quota ? Duration.ofHours(1) : Duration.ofMinutes(1));
            log.warn("YouTube の検索に失敗しました（{}）。{} は参考動画だけで返します",
                    e.getClass().getSimpleName(), quota ? "1時間" : "1分間");
            return reference(kind, query);
        }

        VideoCache row = new VideoCache();
        row.setKind(kind);
        row.setQuery(query);
        if (found != null) {
            row.setVideoId(found.id());
            row.setTitle(found.title());
            row.setChannel(found.channel());
            row.setViewCount(found.viewCount());
        }
        videoCacheMapper.upsert(row);
        return found == null ? reference(kind, query) : new Result(List.of(found), "youtube");
    }

    /** 関連度の高い上位10本を取り、公開・埋め込み可のうち再生回数が一番多い1本。無ければ null。 */
    private Video search(String kind, String query) {
        String searchWords = query + (KIND_MEAL.equals(kind) ? " レシピ 作り方" : " 正しいやり方");
        String raw = client.get().uri(uri -> uri.path("/search")
                        .queryParam("part", "snippet")
                        .queryParam("type", "video")
                        .queryParam("maxResults", 10)
                        .queryParam("relevanceLanguage", "ja")
                        .queryParam("regionCode", "JP")
                        .queryParam("safeSearch", "strict")
                        .queryParam("videoEmbeddable", "true")
                        .queryParam("videoSyndicated", "true")
                        .queryParam("q", "{q}")
                        .build(searchWords))
                .header("X-Goog-Api-Key", apiKey)
                .retrieve()
                .body(String.class);
        List<String> ids = new ArrayList<>();
        for (JsonNode item : objectMapper.readTree(raw).path("items")) {
            String id = item.path("id").path("videoId").asText("");
            if (isVideoId(id)) {
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            return null;
        }

        String details = client.get().uri(uri -> uri.path("/videos")
                        .queryParam("part", "snippet,statistics,status")
                        .queryParam("id", String.join(",", ids))
                        .build())
                .header("X-Goog-Api-Key", apiKey)
                .retrieve()
                .body(String.class);
        List<Video> videos = new ArrayList<>();
        for (JsonNode item : objectMapper.readTree(details).path("items")) {
            String id = item.path("id").asText("");
            String title = HtmlUtils.htmlUnescape(item.path("snippet").path("title").asText(""));
            String channel = HtmlUtils.htmlUnescape(item.path("snippet").path("channelTitle").asText(""));
            boolean embeddable = item.path("status").path("embeddable").asBoolean(false);
            boolean isPublic = "public".equals(item.path("status").path("privacyStatus").asText(""));
            if (isVideoId(id) && !title.isBlank() && !channel.isBlank() && embeddable && isPublic) {
                videos.add(new Video(id, truncate(title), truncate(channel),
                        parseViews(item.path("statistics").path("viewCount").asText("0"))));
            }
        }
        return videos.stream().max(Comparator.comparingLong(Video::viewCount)).orElse(null);
    }

    private static Result reference(String kind, String query) {
        return REFERENCES.stream()
                .filter(reference -> reference.matches(kind, query))
                .findFirst()
                .map(reference -> new Result(List.of(reference.video()), "reference"))
                .orElse(unavailable());
    }

    private static Result unavailable() {
        return new Result(List.of(), "unavailable");
    }

    /** 前後の空白を除き、連続する空白を1つにする。キャッシュの鍵にもなる。 */
    static String normalize(String menu) {
        return menu == null ? "" : menu.strip().replaceAll("\\s+", " ");
    }

    private static boolean isVideoId(String id) {
        return id.matches("[A-Za-z0-9_-]{11}");
    }

    private static long parseViews(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** DB の列（200文字）に収める。 */
    private static String truncate(String value) {
        return value.length() <= 200 ? value : value.substring(0, 200);
    }
}

