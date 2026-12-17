package com.example.toresyoku.service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

import com.example.toresyoku.dto.AiActivityRecord;
import com.example.toresyoku.dto.SuggestionResponse;
import com.example.toresyoku.service.GeminiService.CalorieEstimate;
import com.example.toresyoku.service.GeminiService.MealChatReply;
import com.example.toresyoku.service.GeminiService.WorkoutChatReply;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * AI（Gemini / Claude）から返ってきた JSON 文字列を解釈・検証してアプリの返却型へ変換する。
 */
final class AiResponseParser {

    private static final Logger log = LoggerFactory.getLogger(AiResponseParser.class);
    private static final Set<String> MEAL_TYPES = Set.of("朝食", "昼食", "夕食", "間食");

    private final ObjectMapper objectMapper;

    AiResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    // AI の返答 JSON を受ける形。MealChatReply / WorkoutChatReply で直接受けると、AI が返さない
    // sample（boolean）が欠けているとして Jackson 3 が失敗する（FAIL_ON_NULL_FOR_PRIMITIVES が既定で有効）。
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ModelMealReply(
            String reply, SuggestionResponse.Meal meal, List<ModelActivityRecord> records) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ModelWorkoutReply(
            String reply, List<SuggestionResponse.Training> training, List<ModelActivityRecord> records) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ModelActivityRecord(String date, String name, Integer calories, String mealType) {
    }

    MealChatReply parseMealReply(String raw, boolean generateMenu) {
        try {
            var parsed = objectMapper.readValue(stripCodeFence(raw), ModelMealReply.class);
            if (!StringUtils.hasText(parsed.reply()) || parsed.reply().length() > 6000) {
                throw new GeminiException("AIの返答が空、または長すぎます");
            }
            var meal = parsed.meal();
            if (generateMenu && (meal == null || !StringUtils.hasText(meal.breakfast())
                    || !StringUtils.hasText(meal.lunch()) || !StringUtils.hasText(meal.dinner()))) {
                throw new GeminiException("食事メニューが空でした");
            }
            if (meal != null && !StringUtils.hasText(meal.breakfast())
                    && !StringUtils.hasText(meal.lunch()) && !StringUtils.hasText(meal.dinner())) {
                meal = null;
            } else if (meal != null) {
                meal = new SuggestionResponse.Meal(
                        meal.breakfast(),
                        meal.lunch(),
                        meal.dinner(),
                        StringUtils.hasText(meal.breakfast()) ? sanitizeCalories(meal.breakfastCalories()) : null,
                        StringUtils.hasText(meal.lunch()) ? sanitizeCalories(meal.lunchCalories()) : null,
                        StringUtils.hasText(meal.dinner()) ? sanitizeCalories(meal.dinnerCalories()) : null);
            }
            return new MealChatReply(parsed.reply(), meal, validateRecords(parsed.records(), true), false);
        } catch (GeminiException e) {
            throw e;
        } catch (Exception e) {
            log.error("食事チャットの返答を解釈できませんでした raw={}", GeminiClient.abbreviate(raw), e);
            throw new GeminiException("AIの返答を解釈できませんでした", e);
        }
    }

    WorkoutChatReply parseWorkoutReply(String raw, boolean generateMenu) {
        try {
            var parsed = objectMapper.readValue(stripCodeFence(raw), ModelWorkoutReply.class);
            if (!StringUtils.hasText(parsed.reply()) || parsed.reply().length() > 6000) {
                throw new GeminiException("AIの返答が空、または長すぎます");
            }
            var training = parsed.training() == null || parsed.training().isEmpty() ? null : parsed.training();
            if ((generateMenu && (training == null || training.size() != 3))
                    || (training != null && (training.size() > 3
                            || training.stream().anyMatch(item -> item == null || !StringUtils.hasText(item.name())
                                    || !StringUtils.hasText(item.sets()) || !StringUtils.hasText(item.note()))))) {
                throw new GeminiException("運動メニューの内容が不足しています");
            }
            if (training != null) {
                training = training.stream()
                        .map(item -> new SuggestionResponse.Training(
                                item.name(),
                                item.sets(),
                                item.note(),
                                sanitizeSets(item.recommendedSets()),
                                sanitizeCalories(item.caloriesPerSet())))
                        .toList();
            }
            return new WorkoutChatReply(parsed.reply(), training, validateRecords(parsed.records(), false), false);
        } catch (GeminiException e) {
            throw e;
        } catch (Exception e) {
            log.error("運動チャットの返答を解釈できませんでした raw={}", GeminiClient.abbreviate(raw), e);
            throw new GeminiException("AIの返答を解釈できませんでした", e);
        }
    }

    CalorieEstimate parseCalories(String raw) {
        try {
            JsonNode calories = objectMapper.readTree(stripCodeFence(raw)).path("calories");
            if (!calories.isIntegralNumber() || !calories.canConvertToInt()
                    || calories.intValue() < 0 || calories.intValue() > 100000) {
                throw new GeminiException("推定カロリーの値が不正でした");
            }
            return new CalorieEstimate(calories.intValue());
        } catch (GeminiException e) {
            throw e;
        } catch (Exception e) {
            log.error("推定カロリーを解釈できませんでした raw={}", GeminiClient.abbreviate(raw), e);
            throw new GeminiException("推定カロリーを解釈できませんでした", e);
        }
    }

    private static List<AiActivityRecord> validateRecords(List<ModelActivityRecord> records, boolean meal) {
        if (records == null || records.isEmpty()) {
            return List.of();
        }
        if (records.size() > 20) {
            throw new GeminiException("一度に記録できる件数を超えています");
        }
        LocalDate today = LocalDate.now();
        List<AiActivityRecord> validated = new ArrayList<>();
        for (ModelActivityRecord record : records) {
            if (record == null || !StringUtils.hasText(record.name()) || record.name().strip().length() > 100
                    || record.calories() == null || record.calories() < 0 || record.calories() > 100000) {
                throw new GeminiException("AIが作成した記録の内容が不正でした");
            }
            LocalDate date;
            try {
                date = LocalDate.parse(record.date());
            } catch (DateTimeParseException | NullPointerException e) {
                throw new GeminiException("AIが作成した記録の日付が不正でした", e);
            }
            if (date.isAfter(today) || date.isBefore(today.minusYears(ActivityLogService.MAX_RANGE_YEARS))) {
                throw new GeminiException("記録できない日付が指定されました");
            }
            String mealType = StringUtils.hasText(record.mealType()) ? record.mealType().strip() : null;
            if ((!meal && mealType != null) || (mealType != null && !MEAL_TYPES.contains(mealType))) {
                throw new GeminiException("AIが作成した食事区分が不正でした");
            }
            validated.add(new AiActivityRecord(date, record.name().strip(), record.calories(), mealType));
        }
        return List.copyOf(validated);
    }

    private static Integer sanitizeCalories(Integer calories) {
        if (calories == null || calories < 0 || calories > 100000) {
            return null;
        }
        return calories;
    }

    private static Integer sanitizeSets(Integer sets) {
        if (sets == null || sets < 1 || sets > 99) {
            return null;
        }
        return sets;
    }

    private static String stripCodeFence(String text) {
        String t = text.trim();
        if (t.startsWith("```")) {
            int firstBreak = t.indexOf('\n');
            if (firstBreak > 0) {
                t = t.substring(firstBreak + 1);
            }
            if (t.endsWith("```")) {
                t = t.substring(0, t.length() - 3);
            }
        }
        return t.trim();
    }
}

