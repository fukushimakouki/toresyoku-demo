package com.example.toresyoku.service;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.example.toresyoku.dto.AiActivityRecord;
import com.example.toresyoku.dto.CalorieEstimateRequest;
import com.example.toresyoku.dto.ChatContext;
import com.example.toresyoku.dto.ChatProfile;
import com.example.toresyoku.dto.ChatRequest;
import com.example.toresyoku.dto.SuggestionResponse;
import com.example.toresyoku.service.GeminiException.Reason;

import tools.jackson.databind.ObjectMapper;

/**
 * AI（Gemini / Claude）を呼び出すサービス層の窓口。
 *
 * <p>通信は {@link GeminiClient} / {@link ClaudeClient}、プロンプト構築は {@link AiPromptBuilder}、
 * 返答の解釈は {@link AiResponseParser} へ委譲し、このクラスはモック判定・フォールバック連鎖・
 * 呼び出しログ（{@link AiCallLog}）の記録に専念する。
 *
 * <p>失敗時の順番は「Gemini 本命 → Gemini 予備 → Claude（キーがある人だけ）」。
 */
@Service
public class GeminiService {

    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);

    static final String FEATURE_MEAL_CHAT = "食事チャット";
    static final String FEATURE_WORKOUT_CHAT = "運動チャット";
    static final String FEATURE_CALORIE = "カロリー推定";
    static final String FEATURE_CHECK = "接続テスト";

    private final AiCallLog callLog = new AiCallLog();
    private final GeminiClient geminiClient;
    private final AiPromptBuilder promptBuilder;
    private final AiResponseParser responseParser;
    private final DemoAiProvider demoProvider;
    private final ClaudeClient claude;
    private final String model;
    private final String fallbackModel;
    private final boolean mock;

    /** テスト用。Claude の段を持たない（キー無しの ClaudeClient を使う）。 */
    public GeminiService(
            ObjectMapper objectMapper, String apiKey, String model, String fallbackModel, String baseUrl,
            boolean mock, int connectTimeoutSeconds, int readTimeoutSeconds) {
        this(objectMapper, apiKey, model, fallbackModel, baseUrl, mock, connectTimeoutSeconds, readTimeoutSeconds,
                new ClaudeClient("", "claude-haiku-5-5", "http://localhost", readTimeoutSeconds));
    }

    @Autowired
    public GeminiService(
            ObjectMapper objectMapper,
            @Value("${gemini.api-key:}") String apiKey,
            @Value("${gemini.model}") String model,
            @Value("${gemini.fallback-model:}") String fallbackModel,
            @Value("${gemini.base-url}") String baseUrl,
            @Value("${gemini.mock:false}") boolean mock,
            @Value("${gemini.connect-timeout-seconds:10}") int connectTimeoutSeconds,
            @Value("${gemini.read-timeout-seconds:45}") int readTimeoutSeconds,
            ClaudeClient claude) {
        this.geminiClient = new GeminiClient(objectMapper, apiKey, baseUrl, connectTimeoutSeconds, readTimeoutSeconds);
        this.promptBuilder = new AiPromptBuilder(objectMapper);
        this.responseParser = new AiResponseParser(objectMapper);
        this.demoProvider = new DemoAiProvider(objectMapper);
        this.claude = claude;
        this.model = model;
        this.fallbackModel = fallbackModel == null ? "" : fallbackModel.trim();
        this.mock = mock;
    }

    /** モックで動作中か（画面に注意書きを出すために使う）。 */
    public boolean isUsingMock() {
        return mock || (!geminiClient.hasApiKey() && !claude.available());
    }

    /** /ai-status に出す設定の要約。キーそのものは出さない。 */
    public record Settings(boolean mock, boolean apiKeySet, String model, String fallbackModel,
            boolean claudeKeySet, String claudeModel) {
    }

    public Settings settings() {
        return new Settings(mock, geminiClient.hasApiKey(), model, fallbackModel, claude.available(), claude.model());
    }

    /** 直近の呼び出し結果。 */
    public AiCallLog callLog() {
        return callLog;
    }

    /**
     * 本命・予備・Claude の各モデルに短い質問を1回ずつ送り、つながるかを確かめる。
     * gemini.mock=true でもキーがあれば実際に呼ぶ（キーが生きているかを見るため）。
     */
    public List<AiCallLog.Entry> checkConnection() {
        var targets = new ArrayList<String>();
        targets.add(model);
        if (StringUtils.hasText(fallbackModel) && !fallbackModel.equals(model)) {
            targets.add(fallbackModel);
        }
        String question = "{\"ok\":true} というJSONだけを返してください。";
        var results = new ArrayList<AiCallLog.Entry>();
        for (String target : targets) {
            try {
                geminiClient.generateJson(question, target);
                results.add(callLog.success(FEATURE_CHECK, target));
            } catch (GeminiException e) {
                results.add(callLog.failure(FEATURE_CHECK, target, e));
            }
        }
        if (claude.available()) {
            try {
                claude.complete(question);
                results.add(callLog.success(FEATURE_CHECK, claude.model()));
            } catch (GeminiException e) {
                results.add(callLog.failure(FEATURE_CHECK, claude.model(), e));
            }
        }
        return results;
    }

    /** 相談チャットに付ける「これまでの記録」セクション。テスト互換のため公開している。 */
    static String chatContextSection(ChatContext context) {
        return AiPromptBuilder.chatContextSection(context);
    }

    /**
     * 食事チャットの返答。meal はメニュー作成を頼んだとき（朝・昼・夕すべて）と、
     * 普通の相談で具体的な献立を出したとき（出した食事だけ。ほかは null）に入る。
     */
    public record MealChatReply(
            String reply, SuggestionResponse.Meal meal, List<AiActivityRecord> recorded, boolean sample) {
    }

    /**
     * 運動チャットの返答。training はメニュー作成を頼んだとき（3種目）と、
     * 普通の相談で具体的な運動を出したとき（1〜3種目）に入る。
     */
    public record WorkoutChatReply(
            String reply, List<SuggestionResponse.Training> training, List<AiActivityRecord> recorded, boolean sample) {
    }

    public record CalorieEstimate(int calories) {
    }

    public MealChatReply chatAboutMeals(
            ChatProfile profile, String message, boolean generateMenu, List<ChatRequest.Message> history) {
        return chatAboutMeals(profile, message, generateMenu, history, ChatContext.EMPTY);
    }

    /** 体重の推移と最近の記録を踏まえて食事の相談に答える。 */
    public MealChatReply chatAboutMeals(ChatProfile profile, String message, boolean generateMenu,
            List<ChatRequest.Message> history, ChatContext context) {
        String prompt = promptBuilder.mealChat(profile, message, generateMenu, history, context);
        if (isUsingMock()) {
            var demo = responseParser.parseMealReply(demoProvider.meal(profile, message, generateMenu, history, context), false);
            return new MealChatReply(demo.reply(), demo.meal(), demo.recorded(), true);
        }
        return askWithFallback(FEATURE_MEAL_CHAT, prompt, raw -> responseParser.parseMealReply(raw, generateMenu));
    }

    public WorkoutChatReply chatAboutWorkouts(
            ChatProfile profile, String message, boolean generateMenu, List<ChatRequest.Message> history) {
        return chatAboutWorkouts(profile, message, generateMenu, history, ChatContext.EMPTY);
    }

    /** 体重の推移と最近の記録を踏まえて運動の相談に答える。 */
    public WorkoutChatReply chatAboutWorkouts(ChatProfile profile, String message, boolean generateMenu,
            List<ChatRequest.Message> history, ChatContext context) {
        String prompt = promptBuilder.workoutChat(profile, message, generateMenu, history, context);
        if (isUsingMock()) {
            var demo = responseParser.parseWorkoutReply(demoProvider.workout(profile, message, generateMenu, history, context), false);
            return new WorkoutChatReply(demo.reply(), demo.training(), demo.recorded(), true);
        }
        return askWithFallback(FEATURE_WORKOUT_CHAT, prompt, raw -> responseParser.parseWorkoutReply(raw, generateMenu));
    }

    /** 食事・運動の記録1件からカロリーの目安を推定する。モック中は呼ばないこと。 */
    public CalorieEstimate estimateCalories(CalorieEstimateRequest request) {
        String prompt = promptBuilder.calorieEstimate(request);
        return askWithFallback(FEATURE_CALORIE, prompt, responseParser::parseCalories);
    }

    /** 本命モデルが失敗したら予備モデル・Claude の順で再試行する。 */
    private <T> T askWithFallback(String feature, String prompt, Function<String, T> parse) {
        GeminiException last = null;
        if (geminiClient.hasApiKey()) {
            try {
                return ask(feature, model, () -> geminiClient.generateJson(prompt, model), parse);
            } catch (GeminiException e) {
                last = e;
            }
            if (shouldTryFallbackModel(last)) {
                log.warn("本命モデル {} が失敗したため予備モデル {} で再試行します: {}",
                        model, fallbackModel, last.getMessage());
                try {
                    return ask(feature, fallbackModel, () -> geminiClient.generateJson(prompt, fallbackModel), parse);
                } catch (GeminiException e) {
                    last = e;
                }
            }
        }
        if (claude.available()) {
            if (last != null) {
                log.warn("Gemini が失敗したため Claude {} で再試行します: {}", claude.model(), last.getMessage());
            }
            return ask(feature, claude.model(), () -> claude.complete(prompt), parse);
        }
        throw last != null ? last : new GeminiException(Reason.NO_KEY, "APIキーが設定されていません", null, null);
    }

    /**
     * 予備の Gemini モデルを試す意味があるか。
     * APIキー無効（KEY_INVALID）や課金アカウント全体の残高切れ（CREDIT）は同じキーで別モデルを呼んでも
     * 確実に失敗するため、予備モデルを飛ばして次の段（Claude 等）へ進む。
     */
    private boolean shouldTryFallbackModel(GeminiException error) {
        if (!StringUtils.hasText(fallbackModel) || fallbackModel.equals(model)) {
            return false;
        }
        Reason reason = error.getReason();
        return reason != Reason.KEY_INVALID && reason != Reason.CREDIT;
    }

    /** 1つのモデルに送って返答を読み取り、結果を callLog に残す。 */
    private <T> T ask(String feature, String targetModel, Supplier<String> call, Function<String, T> parse) {
        try {
            T result = parse.apply(call.get());
            callLog.success(feature, targetModel);
            return result;
        } catch (GeminiException e) {
            callLog.failure(feature, targetModel, e);
            throw e;
        }
    }
}

