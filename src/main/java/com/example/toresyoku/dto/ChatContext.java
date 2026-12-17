package com.example.toresyoku.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 相談チャットで AI に渡す「これまでの記録」。体重の推移、最近の食事・運動の記録、
 * および提案メニューの実施チェック・達成率。
 *
 * <p>「使うほど賢くなる」の材料。記録を付けるほど、相談の答えがその人の今までに寄る。
 * すべてサーバー側で DB から組み立てる（画面から送らせない）。
 *
 * @param weights     体重の記録。古い順。空のこともある
 * @param activities  食事・運動の記録。古い順。空のこともある
 * @param achievement 提案メニューの実施状況と達成率。未記録なら {@link AchievementSummary#EMPTY}
 */
public record ChatContext(
        List<WeightPoint> weights,
        List<ActivityPoint> activities,
        AchievementSummary achievement) {

    /** 体重推移の1点（日付と体重）。 */
    public record WeightPoint(LocalDate date, Double weightKg) {
    }

    /** 食事・運動の記録1件。プロンプトに並べるため、日付・種別・1行の要約を持つ。 */
    public record ActivityPoint(LocalDate date, String kind, String text) {
    }

    /** 記録がまだ無い人。 */
    public static final ChatContext EMPTY = new ChatContext(List.of(), List.of(), AchievementSummary.EMPTY);

    public ChatContext(List<WeightPoint> weights, List<ActivityPoint> activities) {
        this(weights, activities, AchievementSummary.EMPTY);
    }

    public ChatContext {
        weights = weights == null ? List.of() : List.copyOf(weights);
        activities = activities == null ? List.of() : List.copyOf(activities);
        achievement = achievement == null ? AchievementSummary.EMPTY : achievement;
    }
}

