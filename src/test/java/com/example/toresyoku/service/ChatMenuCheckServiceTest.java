package com.example.toresyoku.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.example.toresyoku.entity.ActivityLog;
import com.example.toresyoku.entity.ChatExchange;
import com.example.toresyoku.entity.ChatMenuCheck;
import com.example.toresyoku.mapper.ActivityLogMapper;
import com.example.toresyoku.mapper.ChatExchangeMapper;
import com.example.toresyoku.mapper.ChatMenuCheckMapper;
import com.example.toresyoku.mapper.UserMapper;

import tools.jackson.databind.ObjectMapper;

/**
 * {@link ChatMenuCheckService} の単体テスト。
 * チェックの保存・日別集計・全提案を分母とする達成率計算・他人の提案IDの拒否・
 * カロリー付き記録連動（食事/運動・セット数訂正・チェック外し削除・過去提案のnullカロリー）を確認する。
 */
class ChatMenuCheckServiceTest {

    private final ChatExchangeMapper exchangeMapper = mock(ChatExchangeMapper.class);
    private final ChatMenuCheckMapper checkMapper = mock(ChatMenuCheckMapper.class);
    private final ActivityLogMapper activityLogMapper = mock(ActivityLogMapper.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final ChatMenuCheckService service = new ChatMenuCheckService(
            exchangeMapper, checkMapper, activityLogMapper, userMapper, new ObjectMapper());

    @Test
    void 運動メニューの実施チェックを保存して日別と全体の達成率を計算する() {
        ChatExchange ex = workoutExchange(10L, 1L,
                "[{\"name\":\"スクワット\",\"sets\":\"15回×3\",\"note\":\"\"},{\"name\":\"プランク\",\"sets\":\"30秒\",\"note\":\"\"}]");
        when(exchangeMapper.findByIdAndUser(10L, 1L)).thenReturn(ex);
        when(checkMapper.findByExchangeIds(1L, List.of(10L))).thenReturn(List.of());
        when(exchangeMapper.findAllWithMenu(1L)).thenReturn(List.of(ex));
        when(checkMapper.findAllByUser(1L)).thenReturn(List.of(
                row(1L, 10L, "0", "スクワット", true),
                row(1L, 10L, "1", "プランク", false)));

        var result = service.save(1L, 10L, List.of("0", "999"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatMenuCheck>> captor = ArgumentCaptor.forClass(List.class);
        verify(checkMapper).upsertAll(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
        assertThat(captor.getValue().get(0).isDone()).isTrue();
        assertThat(captor.getValue().get(1).isDone()).isFalse();

        // カロリーが無い過去提案でも名前だけで activity_log に登録される
        ArgumentCaptor<ActivityLog> logCaptor = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogMapper).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getKind()).isEqualTo(ActivityLog.KIND_TRAINING);
        assertThat(logCaptor.getValue().getTitle()).isEqualTo("スクワット");
        assertThat(logCaptor.getValue().getCalories()).isNull();
        assertThat(logCaptor.getValue().getRecordedOn()).isEqualTo(LocalDate.now());

        assertThat(result.checkState().recorded()).isTrue();
        assertThat(result.checkState().doneKeys()).containsExactly("0");
        assertThat(result.checkState().percent()).isEqualTo(50);

        assertThat(result.summary().recordedProposals()).isEqualTo(1);
        assertThat(result.summary().percent()).isEqualTo(50);
        assertThat(result.summary().dailyResults()).hasSize(1);
        assertThat(result.summary().dailyResults().get(0).date()).isEqualTo(LocalDate.of(2026, 12, 9));
        assertThat(result.summary().dailyResults().get(0).percent()).isEqualTo(50);
        assertThat(result.summary().recentResults().get(0).missed()).containsExactly("プランク");
    }

    @Test
    void 運動メニューの実績セット数を訂正して保存すると消費カロリーが再計算されて記録に反映される() {
        ChatExchange ex = workoutExchange(20L, 1L,
                "[{\"name\":\"スクワット\",\"sets\":\"15回×3セット\",\"note\":\"\",\"recommendedSets\":3,\"caloriesPerSet\":15}]");
        when(exchangeMapper.findByIdAndUser(20L, 1L)).thenReturn(ex);
        when(checkMapper.findByExchangeIds(1L, List.of(20L))).thenReturn(List.of());
        when(exchangeMapper.findAllWithMenu(1L)).thenReturn(List.of(ex));
        when(checkMapper.findAllByUser(1L)).thenReturn(List.of(row(1L, 20L, "0", "スクワット", true)));
        doAnswer(inv -> {
            ActivityLog arg = inv.getArgument(0);
            arg.setId(501L);
            return 1;
        }).when(activityLogMapper).insert(any(ActivityLog.class));

        var result = service.save(1L, 20L, List.of("0"), Map.of("0", 2));

        ArgumentCaptor<ActivityLog> logCaptor = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogMapper).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getTitle()).isEqualTo("スクワット（2セット）");
        assertThat(logCaptor.getValue().getSets()).isEqualTo(2);
        assertThat(logCaptor.getValue().getCalories()).isEqualTo(30);
        assertThat(logCaptor.getValue().getRecordedOn()).isEqualTo(LocalDate.now());

        assertThat(result.checkState().actualSets()).containsEntry("0", 2);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatMenuCheck>> checkCaptor = ArgumentCaptor.forClass(List.class);
        verify(checkMapper).upsertAll(checkCaptor.capture());
        assertThat(checkCaptor.getValue().get(0).getActualSets()).isEqualTo(2);
        assertThat(checkCaptor.getValue().get(0).getActivityLogId()).isEqualTo(501L);
    }

    @Test
    void 食事メニューのチェック保存で摂取カロリーが記録されチェックを外すと自動削除される() {
        ChatExchange ex = mealExchange(30L, 1L,
                "{\"breakfast\":\"納豆ごはん\",\"lunch\":null,\"dinner\":\"焼き魚定食\",\"breakfastCalories\":480,\"dinnerCalories\":620}");
        when(exchangeMapper.findByIdAndUser(30L, 1L)).thenReturn(ex);
        when(exchangeMapper.findAllWithMenu(1L)).thenReturn(List.of(ex));

        // 1回目: 朝食をチェックして保存 → activity_log へ INSERT
        when(checkMapper.findByExchangeIds(1L, List.of(30L))).thenReturn(List.of());
        when(checkMapper.findAllByUser(1L)).thenReturn(List.of(
                row(1L, 30L, "breakfast", "朝食", true),
                row(1L, 30L, "dinner", "夕食", false)));
        doAnswer(inv -> {
            ActivityLog arg = inv.getArgument(0);
            arg.setId(701L);
            return 1;
        }).when(activityLogMapper).insert(any(ActivityLog.class));

        service.save(1L, 30L, List.of("breakfast"), Map.of());

        ArgumentCaptor<ActivityLog> logCaptor = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogMapper).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getKind()).isEqualTo(ActivityLog.KIND_MEAL);
        assertThat(logCaptor.getValue().getTitle()).isEqualTo("納豆ごはん");
        assertThat(logCaptor.getValue().getMealType()).isEqualTo("朝食");
        assertThat(logCaptor.getValue().getCalories()).isEqualTo(480);

        // 2回目: チェックを外して再保存 → 紐付いていた activity_log(701) を DELETE
        ChatMenuCheck existing = row(1L, 30L, "breakfast", "朝食", true);
        existing.setActivityLogId(701L);
        when(checkMapper.findByExchangeIds(1L, List.of(30L))).thenReturn(List.of(existing));

        service.save(1L, 30L, List.of(), Map.of());

        verify(activityLogMapper).delete(1L, ActivityLog.KIND_MEAL, 701L);
    }

    @Test
    void 未チェックの提案も分母に含めて日にちごとに達成率を分ける() {
        ChatExchange day2Unrecorded = workoutExchange(12L, 1L,
                "[{\"name\":\"腕立て\",\"sets\":\"10回\",\"note\":\"\"},{\"name\":\"腹筋\",\"sets\":\"10回\",\"note\":\"\"}]");
        ChatExchange day1Recorded = mealExchange(11L, 1L,
                "{\"breakfast\":\"納豆ごはん\",\"lunch\":null,\"dinner\":\"焼き魚\"}");
        when(exchangeMapper.findAllWithMenu(1L)).thenReturn(List.of(day2Unrecorded, day1Recorded));
        when(checkMapper.findAllByUser(1L)).thenReturn(List.of(
                row(1L, 11L, "breakfast", "朝食", true),
                row(1L, 11L, "dinner", "夕食", true)));

        var summary = service.summary(1L);

        // 全体: 2提案・全4項目のうち2項目達成 = 50%
        assertThat(summary.recordedProposals()).isEqualTo(2);
        assertThat(summary.doneCount()).isEqualTo(2);
        assertThat(summary.totalCount()).isEqualTo(4);
        assertThat(summary.percent()).isEqualTo(50);

        // 日別: 12/9 は未チェックなので 0/2 (0%)、12/8 は 2/2 (100%)
        assertThat(summary.dailyResults()).hasSize(2);
        assertThat(summary.dailyResults().get(0).date()).isEqualTo(LocalDate.of(2026, 12, 9));
        assertThat(summary.dailyResults().get(0).doneCount()).isEqualTo(0);
        assertThat(summary.dailyResults().get(0).totalCount()).isEqualTo(2);
        assertThat(summary.dailyResults().get(0).percent()).isEqualTo(0);

        assertThat(summary.dailyResults().get(1).date()).isEqualTo(LocalDate.of(2026, 12, 8));
        assertThat(summary.dailyResults().get(1).doneCount()).isEqualTo(2);
        assertThat(summary.dailyResults().get(1).totalCount()).isEqualTo(2);
        assertThat(summary.dailyResults().get(1).percent()).isEqualTo(100);
    }

    @Test
    void 他人の提案や存在しないIDは404になる() {
        when(exchangeMapper.findByIdAndUser(99L, 1L)).thenReturn(null);

        assertThatThrownBy(() -> service.save(1L, 99L, List.of("0")))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    private static ChatExchange workoutExchange(long id, long userId, String menuJson) {
        ChatExchange ex = new ChatExchange();
        ex.setId(id);
        ex.setUserId(userId);
        ex.setTopic(ChatExchange.TOPIC_WORKOUT);
        ex.setMenuJson(menuJson);
        ex.setCreatedAt(LocalDateTime.of(2026, 12, 9, 10, 0));
        return ex;
    }

    private static ChatExchange mealExchange(long id, long userId, String menuJson) {
        ChatExchange ex = new ChatExchange();
        ex.setId(id);
        ex.setUserId(userId);
        ex.setTopic(ChatExchange.TOPIC_MEAL);
        ex.setMenuJson(menuJson);
        ex.setCreatedAt(LocalDateTime.of(2026, 12, 8, 10, 0));
        return ex;
    }

    private static ChatMenuCheck row(long userId, long exchangeId, String key, String name, boolean done) {
        ChatMenuCheck r = new ChatMenuCheck();
        r.setUserId(userId);
        r.setExchangeId(exchangeId);
        r.setItemKey(key);
        r.setItemName(name);
        r.setDone(done);
        return r;
    }
}

