package com.example.toresyoku.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.example.toresyoku.dto.ChatContext;
import com.example.toresyoku.entity.ActivityLog;
import com.example.toresyoku.mapper.ActivityLogMapper;

/**
 * 食事・運動の記録（activity_log）の参照。AI相談チャットへ渡す最近の記録をまとめる。
 */
@Service
public class ActivityLogService {

    /** 一覧取得の上限。期間を広げすぎても画面が重くならないように。 */
    public static final int LIST_LIMIT = 500;

    /** 記録対象として許容する過去年数の上限。 */
    public static final int MAX_RANGE_YEARS = 5;

    /** プロンプトに載せる日数。1週間あれば「最近何を食べたか・やったか」は伝わる。 */
    public static final int CONTEXT_DAYS = 7;

    /** プロンプトに載せる件数（食事・運動それぞれ）。多すぎると指示が薄まる。 */
    public static final int CONTEXT_COUNT = 10;

    private final ActivityLogMapper activityLogMapper;

    public ActivityLogService(ActivityLogMapper activityLogMapper) {
        this.activityLogMapper = activityLogMapper;
    }

    /**
     * プロンプトに載せる最近の記録。直近 {@link #CONTEXT_DAYS} 日の食事・運動をそれぞれ
     * {@link #CONTEXT_COUNT} 件まで、古い順に。
     */
    public List<ChatContext.ActivityPoint> recentPoints(Long userId) {
        LocalDate today = LocalDate.now();
        LocalDate from = today.minusDays(CONTEXT_DAYS - 1);
        List<ActivityLog> rows = new ArrayList<>();
        rows.addAll(activityLogMapper.findByRange(userId, ActivityLog.KIND_MEAL, from, today, CONTEXT_COUNT));
        rows.addAll(activityLogMapper.findByRange(userId, ActivityLog.KIND_TRAINING, from, today, CONTEXT_COUNT));
        return rows.stream()
                .sorted(Comparator.comparing(ActivityLog::getRecordedOn).thenComparing(ActivityLog::getId))
                .map(r -> new ChatContext.ActivityPoint(r.getRecordedOn(), r.isMeal() ? "食事" : "運動", summary(r)))
                .toList();
    }

    /** 記録1件を1行の文章にする。空の項目は書かない。 */
    static String summary(ActivityLog r) {
        var parts = new ArrayList<String>();
        if (r.isMeal()) {
            if (r.getMealType() != null) {
                parts.add(r.getMealType());
            }
            parts.add(r.getTitle());
            if (StringUtils.hasText(r.getQuantity())) {
                parts.add("量: " + r.getQuantity());
            }
        } else {
            parts.add(r.getTitle());
            if (r.getMinutes() != null) {
                parts.add(r.getMinutes() + "分");
            }
            if (r.getSets() != null) {
                parts.add(r.getSets() + "セット");
            }
            if (r.getReps() != null) {
                parts.add(r.getReps() + "回");
            }
        }
        if (r.getCalories() != null) {
            parts.add(r.getCalories() + "kcal");
        }
        if (StringUtils.hasText(r.getDetail())) {
            // 改行があると箇条書きが崩れるので1行にまとめる。
            parts.add("メモ: " + r.getDetail().strip().replaceAll("\\s+", " "));
        }
        return String.join(" ", parts);
    }
}

