package com.example.toresyoku.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import com.example.toresyoku.dto.AchievementSummary;
import com.example.toresyoku.dto.ChatMenuCheckState;
import com.example.toresyoku.dto.SuggestionResponse;
import com.example.toresyoku.entity.ActivityLog;
import com.example.toresyoku.entity.ChatExchange;
import com.example.toresyoku.entity.ChatMenuCheck;
import com.example.toresyoku.mapper.ActivityLogMapper;
import com.example.toresyoku.mapper.ChatExchangeMapper;
import com.example.toresyoku.mapper.ChatMenuCheckMapper;
import com.example.toresyoku.mapper.UserMapper;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * チャットで提案されたメニューの実施チェックの保存・日別達成率集計・活動記録（{@code activity_log}）との連動を行うサービス。
 *
 * <p>AI が提案した全メニュー項目を分母とし、日にちごとの達成率（{@code dailyResults}）と
 * 全体達成率を集計する。チェックを付けて保存した項目は保存日（今日）の {@code activity_log} に
 * 摂取／消費カロリー付きで自動登録・更新され、チェックを外して再保存すると自動削除される。
 */
@Service
public class ChatMenuCheckService {

    /** AI プロンプトの文脈に含める直近のメニュー提案件数。 */
    public static final int RECENT_PROPOSAL_LIMIT = 3;

    /** 種目名の保存上限（chat_menu_check.item_name は VARCHAR(200)）。 */
    private static final int NAME_LIMIT = 200;

    /** activity_log.title の保存上限（VARCHAR(100)）。 */
    private static final int ACTIVITY_TITLE_LIMIT = 100;

    /** 運動の実績セット数の上限。 */
    private static final int MAX_SETS = 99;

    /** カロリーの保存上限。 */
    private static final int MAX_CALORIES = 100000;

    private static final String SYNC_DETAIL = "提案メニューの実施チェックから記録";

    private static final List<String[]> MEAL_SLOTS = List.of(
            new String[] { "breakfast", "朝食" },
            new String[] { "lunch", "昼食" },
            new String[] { "dinner", "夕食" });

    private final ChatExchangeMapper chatExchangeMapper;
    private final ChatMenuCheckMapper chatMenuCheckMapper;
    private final ActivityLogMapper activityLogMapper;
    private final UserMapper userMapper;
    private final ObjectMapper objectMapper;

    public ChatMenuCheckService(
            ChatExchangeMapper chatExchangeMapper,
            ChatMenuCheckMapper chatMenuCheckMapper,
            ActivityLogMapper activityLogMapper,
            UserMapper userMapper,
            ObjectMapper objectMapper) {
        this.chatExchangeMapper = chatExchangeMapper;
        this.chatMenuCheckMapper = chatMenuCheckMapper;
        this.activityLogMapper = activityLogMapper;
        this.userMapper = userMapper;
        this.objectMapper = objectMapper;
    }

    /** 保存 API の返り値。更新された提案のチェック状態と最新の達成率サマリーをまとめて返す。 */
    public record SaveResult(ChatMenuCheckState checkState, AchievementSummary summary) {
    }

    private record MenuItem(
            String key,
            String name,
            String recordTitle,
            String mealType,
            Integer calories,
            Integer recommendedSets,
            Integer caloriesPerSet) {
    }

    /** 従来の3引数シグネチャ（実績セット数指定なし）。 */
    @Transactional
    public SaveResult save(Long userId, Long exchangeId, List<String> doneKeys) {
        return save(userId, exchangeId, doneKeys, Map.of());
    }

    /**
     * 1つの提案に対する実施チェックを保存し、チェック状態に応じて今日の {@code activity_log} を連動更新する。
     * 提案に含まれる全項目を書き直すため、チェックが外れた項目は {@code done = false} となり、
     * 連動していた記録も自動で取り消される。
     */
    @Transactional
    public SaveResult save(Long userId, Long exchangeId, List<String> doneKeys, Map<String, Integer> actualSetsInput) {
        userMapper.lockById(userId);

        ChatExchange exchange = chatExchangeMapper.findByIdAndUser(exchangeId, userId);
        if (exchange == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "対象の提案が見つかりません。");
        }
        List<MenuItem> items = extractMenuItems(exchange);
        if (items.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "この会話にはチェック対象のメニューがありません。");
        }

        boolean isMeal = ChatExchange.TOPIC_MEAL.equals(exchange.getTopic());
        String kind = isMeal ? ActivityLog.KIND_MEAL : ActivityLog.KIND_TRAINING;
        LocalDate today = LocalDate.now();

        Map<String, ChatMenuCheck> existingByKey = new HashMap<>();
        for (ChatMenuCheck existing : chatMenuCheckMapper.findByExchangeIds(userId, List.of(exchangeId))) {
            existingByKey.put(existing.getItemKey(), existing);
        }

        Set<String> checked = doneKeys == null ? Set.of() : new HashSet<>(doneKeys);
        Map<String, Integer> requestedSets = actualSetsInput == null ? Map.of() : actualSetsInput;

        List<ChatMenuCheck> rows = new ArrayList<>();
        List<String> savedDoneKeys = new ArrayList<>();
        Map<String, Integer> savedActualSets = new LinkedHashMap<>();
        int doneCount = 0;

        for (MenuItem item : items) {
            boolean isDone = checked.contains(item.key());
            ChatMenuCheck prev = existingByKey.get(item.key());
            Long prevActivityId = prev == null ? null : prev.getActivityLogId();

            Integer resolvedSets = isMeal
                    ? null
                    : resolveActualSets(requestedSets.get(item.key()),
                            prev == null ? null : prev.getActualSets(),
                            item.recommendedSets());

            Long syncedActivityId;
            if (isDone) {
                syncedActivityId = syncActivityLog(userId, kind, today, item, resolvedSets, prevActivityId);
                doneCount++;
                savedDoneKeys.add(item.key());
            } else {
                if (prevActivityId != null) {
                    activityLogMapper.delete(userId, kind, prevActivityId);
                }
                syncedActivityId = null;
            }

            if (resolvedSets != null) {
                savedActualSets.put(item.key(), resolvedSets);
            }

            ChatMenuCheck row = new ChatMenuCheck();
            row.setUserId(userId);
            row.setExchangeId(exchangeId);
            row.setItemKey(item.key());
            row.setItemName(trim(item.name(), NAME_LIMIT));
            row.setDone(isDone);
            row.setActualSets(resolvedSets);
            row.setActivityLogId(syncedActivityId);
            rows.add(row);
        }

        chatMenuCheckMapper.upsertAll(rows);
        ChatMenuCheckState state = ChatMenuCheckState.of(true, savedDoneKeys, doneCount, items.size(), savedActualSets);
        return new SaveResult(state, summary(userId));
    }

    /** チャット履歴一覧用に、複数の提案 ID に対するチェック状態をまとめて取得する。 */
    @Transactional(readOnly = true)
    public Map<Long, ChatMenuCheckState> statesByExchangeIds(Long userId, List<Long> exchangeIds) {
        if (exchangeIds == null || exchangeIds.isEmpty()) {
            return Map.of();
        }
        List<ChatMenuCheck> rows = chatMenuCheckMapper.findByExchangeIds(userId, exchangeIds);
        Map<Long, List<ChatMenuCheck>> grouped = new HashMap<>();
        for (ChatMenuCheck row : rows) {
            grouped.computeIfAbsent(row.getExchangeId(), k -> new ArrayList<>()).add(row);
        }

        Map<Long, ChatMenuCheckState> result = new HashMap<>();
        for (var entry : grouped.entrySet()) {
            List<ChatMenuCheck> list = entry.getValue();
            List<String> doneKeys = new ArrayList<>();
            Map<String, Integer> actualSets = new LinkedHashMap<>();
            int doneCount = 0;
            for (ChatMenuCheck row : list) {
                if (row.isDone()) {
                    doneCount++;
                    doneKeys.add(row.getItemKey());
                }
                if (row.getActualSets() != null) {
                    actualSets.put(row.getItemKey(), row.getActualSets());
                }
            }
            result.put(entry.getKey(), ChatMenuCheckState.of(true, doneKeys, doneCount, list.size(), actualSets));
        }
        return result;
    }

    /**
     * AI が提案した全メニューを分母として、日別達成率・全体達成率・直近提案の実施内訳を返す。
     * メニュー提案が1件も無ければ {@link AchievementSummary#EMPTY}。
     */
    @Transactional(readOnly = true)
    public AchievementSummary summary(Long userId) {
        List<ChatExchange> allMenus = chatExchangeMapper.findAllWithMenu(userId);
        if (allMenus.isEmpty()) {
            return AchievementSummary.EMPTY;
        }

        List<ChatMenuCheck> allChecks = chatMenuCheckMapper.findAllByUser(userId);
        Map<Long, Map<String, ChatMenuCheck>> checksByExchange = new HashMap<>();
        for (ChatMenuCheck row : allChecks) {
            checksByExchange
                    .computeIfAbsent(row.getExchangeId(), k -> new HashMap<>())
                    .put(row.getItemKey(), row);
        }

        int totalProposals = 0;
        int totalDone = 0;
        int totalItems = 0;
        // allMenus は新しい順なので、LinkedHashMap で日付の新しい順をそのまま保つ。
        Map<LocalDate, int[]> dailyCounts = new LinkedHashMap<>();
        List<AchievementSummary.RecentProposalResult> recentResults = new ArrayList<>();

        for (ChatExchange exchange : allMenus) {
            List<MenuItem> items = extractMenuItems(exchange);
            if (items.isEmpty()) {
                continue;
            }
            totalProposals++;
            LocalDate date = exchange.getCreatedAt() == null
                    ? LocalDate.now()
                    : exchange.getCreatedAt().toLocalDate();
            Map<String, ChatMenuCheck> savedMap = checksByExchange.get(exchange.getId());
            boolean recorded = savedMap != null && !savedMap.isEmpty();

            int done = 0;
            List<String> missed = new ArrayList<>();
            for (MenuItem item : items) {
                ChatMenuCheck check = savedMap == null ? null : savedMap.get(item.key());
                if (check != null && check.isDone()) {
                    done++;
                } else {
                    missed.add(item.name());
                }
            }

            totalDone += done;
            totalItems += items.size();

            int[] bucket = dailyCounts.computeIfAbsent(date, k -> new int[3]);
            bucket[0] += 1;
            bucket[1] += done;
            bucket[2] += items.size();

            if (recentResults.size() < RECENT_PROPOSAL_LIMIT) {
                String topicLabel = ChatExchange.TOPIC_MEAL.equals(exchange.getTopic()) ? "食事" : "運動";
                recentResults.add(new AchievementSummary.RecentProposalResult(
                        date, topicLabel, recorded, done, items.size(), missed));
            }
        }

        if (totalItems == 0) {
            return AchievementSummary.EMPTY;
        }

        List<AchievementSummary.DailyResult> dailyResults = new ArrayList<>();
        for (var entry : dailyCounts.entrySet()) {
            int[] c = entry.getValue();
            dailyResults.add(AchievementSummary.DailyResult.of(entry.getKey(), c[0], c[1], c[2]));
        }

        return AchievementSummary.of(totalProposals, totalDone, totalItems, dailyResults, recentResults);
    }

    private Long syncActivityLog(
            Long userId, String kind, LocalDate today, MenuItem item, Integer resolvedSets, Long prevActivityId) {
        boolean isMeal = ActivityLog.KIND_MEAL.equals(kind);
        ActivityLog logRow = new ActivityLog();
        logRow.setUserId(userId);
        logRow.setKind(kind);
        logRow.setRecordedOn(today);
        logRow.setDetail(SYNC_DETAIL);

        if (isMeal) {
            logRow.setTitle(trim(item.recordTitle(), ACTIVITY_TITLE_LIMIT));
            logRow.setMealType(item.mealType());
            logRow.setCalories(item.calories());
        } else {
            String title = resolvedSets != null
                    ? item.recordTitle() + "（" + resolvedSets + "セット）"
                    : item.recordTitle();
            logRow.setTitle(trim(title, ACTIVITY_TITLE_LIMIT));
            logRow.setSets(resolvedSets);
            logRow.setCalories(computeWorkoutCalories(item.caloriesPerSet(), resolvedSets));
        }

        if (prevActivityId != null && activityLogMapper.findByIdAndUser(userId, kind, prevActivityId) != null) {
            logRow.setId(prevActivityId);
            activityLogMapper.update(logRow);
            return prevActivityId;
        }
        activityLogMapper.insert(logRow);
        return logRow.getId();
    }

    private static Integer resolveActualSets(Integer requested, Integer previous, Integer recommended) {
        if (isValidSets(requested)) {
            return requested;
        }
        if (isValidSets(previous)) {
            return previous;
        }
        if (isValidSets(recommended)) {
            return recommended;
        }
        return null;
    }

    private static boolean isValidSets(Integer sets) {
        return sets != null && sets >= 1 && sets <= MAX_SETS;
    }

    private static Integer computeWorkoutCalories(Integer caloriesPerSet, Integer sets) {
        if (caloriesPerSet == null || sets == null || caloriesPerSet < 0) {
            return null;
        }
        long total = (long) caloriesPerSet * sets;
        return (int) Math.min(MAX_CALORIES, total);
    }

    private List<MenuItem> extractMenuItems(ChatExchange exchange) {
        if (!StringUtils.hasText(exchange.getMenuJson())) {
            return List.of();
        }
        List<MenuItem> items = new ArrayList<>();
        if (ChatExchange.TOPIC_MEAL.equals(exchange.getTopic())) {
            SuggestionResponse.Meal meal = objectMapper.readValue(
                    exchange.getMenuJson(), SuggestionResponse.Meal.class);
            if (meal != null) {
                for (String[] slot : MEAL_SLOTS) {
                    String text = mealText(meal, slot[0]);
                    if (StringUtils.hasText(text)) {
                        items.add(new MenuItem(
                                slot[0], slot[1], text.trim(), slot[1],
                                mealCalories(meal, slot[0]), null, null));
                    }
                }
            }
        } else {
            List<SuggestionResponse.Training> trainings = objectMapper.readValue(
                    exchange.getMenuJson(), new TypeReference<List<SuggestionResponse.Training>>() { });
            if (trainings != null) {
                for (int i = 0; i < trainings.size(); i++) {
                    SuggestionResponse.Training t = trainings.get(i);
                    if (t != null && StringUtils.hasText(t.name())) {
                        String name = t.name().trim();
                        items.add(new MenuItem(
                                String.valueOf(i), name, name, null,
                                null, t.recommendedSets(), t.caloriesPerSet()));
                    }
                }
            }
        }
        return items;
    }

    private static String mealText(SuggestionResponse.Meal meal, String slot) {
        return switch (slot) {
            case "breakfast" -> meal.breakfast();
            case "lunch" -> meal.lunch();
            case "dinner" -> meal.dinner();
            default -> null;
        };
    }

    private static Integer mealCalories(SuggestionResponse.Meal meal, String slot) {
        Integer cal = switch (slot) {
            case "breakfast" -> meal.breakfastCalories();
            case "lunch" -> meal.lunchCalories();
            case "dinner" -> meal.dinnerCalories();
            default -> null;
        };
        if (cal == null || cal < 0 || cal > MAX_CALORIES) {
            return null;
        }
        return cal;
    }

    private static String trim(String name, int limit) {
        if (name == null) {
            return "";
        }
        return name.length() <= limit ? name : name.substring(0, limit);
    }
}

