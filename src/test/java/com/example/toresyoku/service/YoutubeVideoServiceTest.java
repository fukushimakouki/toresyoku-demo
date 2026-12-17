package com.example.toresyoku.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.example.toresyoku.entity.VideoCache;
import com.example.toresyoku.mapper.VideoCacheMapper;

import tools.jackson.databind.ObjectMapper;

/**
 * 参考動画の探し方。本物の YouTube と DB は使わない（RestClient と Mapper を差し替える）。
 */
class YoutubeVideoServiceTest {

    /** video_cache 表の代わり。 */
    static class MemoryCache implements VideoCacheMapper {
        final Map<String, VideoCache> rows = new HashMap<>();

        @Override
        public VideoCache find(String kind, String query) {
            return rows.get(kind + ":" + query);
        }

        @Override
        public int upsert(VideoCache row) {
            row.setFetchedAt(LocalDateTime.now());
            rows.put(row.getKind() + ":" + row.getQuery(), row);
            return 1;
        }
    }

    private final MemoryCache cache = new MemoryCache();
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    private YoutubeVideoService service(String apiKey) {
        return new YoutubeVideoService(new ObjectMapper(), cache, apiKey, builder);
    }

    private static final String SEARCH = """
            {"items":[
              {"id":{"videoId":"abcdefghijk"},"snippet":{"title":"料理の作り方","channelTitle":"投稿チャンネル"}},
              {"id":{"videoId":"zyxwvutsrqp"},"snippet":{"title":"人気の作り方","channelTitle":"人気チャンネル"}},
              {"id":{"videoId":"https://example.com/bad"},"snippet":{"title":"bad","channelTitle":"bad"}}
            ]}
            """;

    private static final String DETAILS = """
            {"items":[
              {"id":"abcdefghijk","snippet":{"title":"料理の作り方","channelTitle":"投稿チャンネル"},
               "statistics":{"viewCount":"1234567"},"status":{"privacyStatus":"public","embeddable":true}},
              {"id":"zyxwvutsrqp","snippet":{"title":"人気の&amp;作り方","channelTitle":"人気チャンネル"},
               "statistics":{"viewCount":"9876543"},"status":{"privacyStatus":"public","embeddable":true}},
              {"id":"privatevide","snippet":{"title":"限定公開","channelTitle":"誰か"},
               "statistics":{"viewCount":"99999999"},"status":{"privacyStatus":"unlisted","embeddable":true}}
            ]}
            """;

    @Test
    void 関連度順の上位から再生回数が一番多い公開動画を選び7日間はAPIを呼ばない() {
        server.expect(requestTo(Matchers.containsString("/search")))
                .andExpect(queryParam("type", "video"))
                .andExpect(queryParam("videoEmbeddable", "true"))
                .andExpect(queryParam("maxResults", "10"))
                // 再生回数順で検索すると関係の薄い動画が混ざるので、検索は関連度順（order を付けない）。
                .andExpect(request -> assertThat(request.getURI().getRawQuery()).doesNotContain("order="))
                .andExpect(header("X-Goog-Api-Key", "private-test-key"))
                .andRespond(withSuccess(SEARCH, MediaType.APPLICATION_JSON));
        server.expect(requestTo(Matchers.containsString("/videos")))
                .andExpect(queryParam("part", "snippet,statistics,status"))
                .andExpect(queryParam("id", "abcdefghijk,zyxwvutsrqp"))
                .andRespond(withSuccess(DETAILS, MediaType.APPLICATION_JSON));

        var service = service("private-test-key");
        var result = service.find("meal", "  野菜   スープ ");
        assertThat(result.source()).isEqualTo("youtube");
        assertThat(result.videos()).containsExactly(
                new YoutubeVideoService.Video("zyxwvutsrqp", "人気の&作り方", "人気チャンネル", 9876543));

        // 2回目は DB（ここでは MemoryCache）から。空白の違いも同じ献立として扱う。
        assertThat(service.find("meal", "野菜 スープ")).isEqualTo(result);
        server.verify();
    }

    @Test
    void 古い結果は調べ直す() {
        VideoCache old = new VideoCache();
        old.setKind("workout");
        old.setQuery("懸垂");
        old.setVideoId("abcdefghijk");
        old.setTitle("古い動画");
        old.setChannel("古いチャンネル");
        cache.rows.put("workout:懸垂", old);
        old.setFetchedAt(LocalDateTime.now().minusDays(8));

        server.expect(requestTo(Matchers.containsString("/search")))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        var result = service("private-test-key").find("workout", "懸垂");
        assertThat(result.videos()).isEmpty();
        // 見つからなかったことも残して、同じ検索を繰り返さない。
        assertThat(cache.find("workout", "懸垂").getVideoId()).isNull();
        server.verify();
    }

    @Test
    void キーが無ければAPIを呼ばず確認済みの参考動画だけを返す() {
        server.expect(never(), anything());
        var service = service("");
        assertThat(service.find("workout", "スクワット").videos().getFirst().id()).isEqualTo("zSLVXnpVOHQ");
        assertThat(service.find("workout", "自重 スクワット").videos().getFirst().id()).isEqualTo("zSLVXnpVOHQ");
        assertThat(service.find("meal", "鶏むね肉のソテーと玄米").videos().getFirst().id()).isEqualTo("2MLQYuzSzOU");
        assertThat(service.find("meal", "鶏胸肉の照り焼き").videos().getFirst().id()).isEqualTo("1unpJusyFBk");
        assertThat(service.find("meal", "オートミールの卵雑炊").source()).isEqualTo("reference");
        // 種目は名前が完全に一致するときだけ。献立と運動も混ぜない。
        assertThat(service.find("workout", "バーベルスクワット").videos()).isEmpty();
        assertThat(service.find("meal", "スクワット").source()).isEqualTo("unavailable");
        assertThat(cache.rows).isEmpty();
        server.verify();
    }

    @Test
    void APIが失敗しても提案は止めずしばらくはAPIを呼ばない() {
        server.expect(anything()).andRespond(withServerError());
        var service = service("private-test-key");
        assertThat(service.find("workout", "スクワット").source()).isEqualTo("reference");
        // 1回目の失敗の後は呼ばない（server は1回しか受けない設定。2回目が来たら verify で落ちる）。
        assertThat(service.find("meal", "野菜スープ").source()).isEqualTo("unavailable");
        assertThat(cache.rows).isEmpty();
        server.verify();
    }

    @Test
    void 割当量を使い切ったときも参考動画で返す() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.FORBIDDEN));
        var service = service("private-test-key");
        assertThat(service.find("meal", "鶏むね肉のソテー").videos().getFirst().id()).isEqualTo("2MLQYuzSzOU");
        server.verify();
    }
}

