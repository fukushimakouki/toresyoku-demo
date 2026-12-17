package com.example.toresyoku.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 提案メニューの達成率サマリー。
 *
 * <p>AI が提案した全メニュー項目を分母とし、日別の達成率（{@code dailyResults}）と
 * 全体の達成率、および直近の提案ごとの実施内訳（{@code recentResults}）を保持する。
 * ダッシュボードの日別達成率表示と、AI への次回提案プロンプト（強度調整）の両方で使う。
 */
public record AchievementSummary(
        int recordedProposals,
        int doneCount,
        int totalCount,
        int percent,
        List<DailyResult> dailyResults,
        List<RecentProposalResult> recentResults) {

    /** 1日ごとの提案達成率。 */
    public record DailyResult(
            LocalDate date,
            int proposalCount,
            int doneCount,
            int totalCount,
            int percent) {

        public static DailyResult of(LocalDate date, int proposalCount, int doneCount, int totalCount) {
            int pct = totalCount <= 0 ? 0 : (int) Math.round(doneCount * 100.0 / totalCount);
            return new DailyResult(date, proposalCount, doneCount, totalCount, pct);
        }
    }

    /** 直近のメニュー提案1件分の実施内訳。AI プロンプトの文脈に使う。 */
    public record RecentProposalResult(
            LocalDate date,
            String topic,
            boolean recorded,
            int doneCount,
            int totalCount,
            List<String> missed) {

        public RecentProposalResult {
            missed = missed == null ? List.of() : List.copyOf(missed);
        }
    }

    public static final AchievementSummary EMPTY =
            new AchievementSummary(0, 0, 0, 0, List.of(), List.of());

    public AchievementSummary {
        dailyResults = dailyResults == null ? List.of() : List.copyOf(dailyResults);
        recentResults = recentResults == null ? List.of() : List.copyOf(recentResults);
    }

    public boolean hasRecords() {
        return totalCount > 0;
    }

    public static AchievementSummary of(
            int totalProposals, int doneCount, int totalCount,
            List<DailyResult> dailyResults, List<RecentProposalResult> recentResults) {
        int pct = totalCount <= 0 ? 0 : (int) Math.round(doneCount * 100.0 / totalCount);
        return new AchievementSummary(totalProposals, doneCount, totalCount, pct, dailyResults, recentResults);
    }

    /** テスト互換用の簡易ファクトリ。 */
    public static AchievementSummary of(
            int totalProposals, int doneCount, int totalCount, List<RecentProposalResult> recentResults) {
        return of(totalProposals, doneCount, totalCount, List.of(), recentResults);
    }
}

