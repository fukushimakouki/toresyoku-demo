package com.example.toresyoku.controller;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.toresyoku.dto.AchievementSummary;
import com.example.toresyoku.dto.AiActivityRecord;
import com.example.toresyoku.dto.CalorieEstimateRequest;
import com.example.toresyoku.dto.ChatContext;
import com.example.toresyoku.dto.ChatMenuCheckRequest;
import com.example.toresyoku.dto.ChatProfile;
import com.example.toresyoku.dto.ChatRequest;
import com.example.toresyoku.dto.SuggestionResponse;
import com.example.toresyoku.entity.ChatExchange;
import com.example.toresyoku.entity.Profile;
import com.example.toresyoku.security.LoginUser;
import com.example.toresyoku.service.ActivityLogService;
import com.example.toresyoku.service.ChatHistoryService;
import com.example.toresyoku.service.ChatMenuCheckService;
import com.example.toresyoku.service.DashboardRecordService;
import com.example.toresyoku.service.GeminiException;
import com.example.toresyoku.service.GeminiService;
import com.example.toresyoku.service.ProfileService;
import com.example.toresyoku.service.WeightLogService;

/**
 * ダッシュボードの AI 機能（食事チャット・運動チャット・カロリー推定・提案の実施チェック）。
 *
 * <p>チャットの会話は {@link ChatHistoryService} で保存し、画面を開き直しても続きから話せる。
 * AI に渡す会話の文脈・体重推移・活動記録・提案達成率も画面からは受け取らず DB から読む。
 * API キーが無い・モックのときは、チャットはサンプルを返し、カロリー推定は 503 で手入力を案内する。
 */
@RestController
@RequestMapping("/api")
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    private final GeminiService geminiService;
    private final ProfileService profileService;
    private final WeightLogService weightLogService;
    private final ChatHistoryService chatHistoryService;
    private final ChatMenuCheckService chatMenuCheckService;
    private final DashboardRecordService recordService;
    private final ActivityLogService activityLogService;

    public ChatController(
            GeminiService geminiService,
            ProfileService profileService,
            WeightLogService weightLogService,
            ChatHistoryService chatHistoryService,
            ChatMenuCheckService chatMenuCheckService,
            DashboardRecordService recordService,
            ActivityLogService activityLogService) {
        this.geminiService = geminiService;
        this.profileService = profileService;
        this.weightLogService = weightLogService;
        this.chatHistoryService = chatHistoryService;
        this.chatMenuCheckService = chatMenuCheckService;
        this.recordService = recordService;
        this.activityLogService = activityLogService;
    }

    /** 食事チャットの応答。保存された会話 ID（exchangeId）を添えて返す。 */
    public record MealChatResponse(
            Long exchangeId, String reply, SuggestionResponse.Meal meal,
            List<AiActivityRecord> recorded, boolean sample) {
    }

    /** 運動チャットの応答。保存された会話 ID（exchangeId）を添えて返す。 */
    public record WorkoutChatResponse(
            Long exchangeId, String reply, List<SuggestionResponse.Training> training,
            List<AiActivityRecord> recorded, boolean sample) {
    }

    @GetMapping("/meal-chat/history")
    public ResponseEntity<List<ChatHistoryService.Item>> mealHistory(@AuthenticationPrincipal LoginUser loginUser) {
        return history(loginUser, ChatExchange.TOPIC_MEAL);
    }

    @GetMapping("/workout-chat/history")
    public ResponseEntity<List<ChatHistoryService.Item>> workoutHistory(@AuthenticationPrincipal LoginUser loginUser) {
        return history(loginUser, ChatExchange.TOPIC_WORKOUT);
    }

    @GetMapping("/chat-checks/summary")
    public ResponseEntity<AchievementSummary> achievementSummary(@AuthenticationPrincipal LoginUser loginUser) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(chatMenuCheckService.summary(loginUser.getId()));
    }

    @PutMapping("/chat-checks/{exchangeId}")
    public ResponseEntity<ChatMenuCheckService.SaveResult> saveMenuCheck(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable("exchangeId") Long exchangeId,
            @RequestBody(required = false) ChatMenuCheckRequest request) {
        List<String> doneKeys = request == null ? List.of() : request.doneKeys();
        Map<String, Integer> actualSets = request == null ? Map.of() : request.actualSets();
        return ResponseEntity.ok(chatMenuCheckService.save(loginUser.getId(), exchangeId, doneKeys, actualSets));
    }

    private ResponseEntity<List<ChatHistoryService.Item>> history(LoginUser loginUser, String topic) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(chatHistoryService.list(loginUser.getId(), topic));
    }

    @PostMapping("/meal-chat")
    public ResponseEntity<?> mealChat(
            @AuthenticationPrincipal LoginUser loginUser, @Validated @RequestBody ChatRequest request) {
        ChatProfile profile = profileOf(loginUser);
        if (profile == null) {
            return noProfile();
        }
        try {
            var reply = geminiService.chatAboutMeals(profile, request.message(), request.generateMenu(),
                    chatHistoryService.context(loginUser.getId(), ChatExchange.TOPIC_MEAL), contextOf(loginUser));
            recordService.addFromAi(loginUser.getId(), com.example.toresyoku.entity.ActivityLog.KIND_MEAL,
                    reply.recorded());
            ChatExchange saved = chatHistoryService.save(loginUser.getId(), ChatExchange.TOPIC_MEAL,
                    request.message(), reply.reply(), reply.sample(), reply.meal());
            return ResponseEntity.ok(new MealChatResponse(
                    saved.getId(), reply.reply(), reply.meal(), reply.recorded(), reply.sample()));
        } catch (GeminiException e) {
            log.warn("食事チャットに失敗しました: {}", e.getMessage());
            return aiError("AIが応答できませんでした。", e);
        }
    }

    @PostMapping("/workout-chat")
    public ResponseEntity<?> workoutChat(
            @AuthenticationPrincipal LoginUser loginUser, @Validated @RequestBody ChatRequest request) {
        ChatProfile profile = profileOf(loginUser);
        if (profile == null) {
            return noProfile();
        }
        try {
            var reply = geminiService.chatAboutWorkouts(profile, request.message(), request.generateMenu(),
                    chatHistoryService.context(loginUser.getId(), ChatExchange.TOPIC_WORKOUT), contextOf(loginUser));
            recordService.addFromAi(loginUser.getId(), com.example.toresyoku.entity.ActivityLog.KIND_TRAINING,
                    reply.recorded());
            ChatExchange saved = chatHistoryService.save(loginUser.getId(), ChatExchange.TOPIC_WORKOUT,
                    request.message(), reply.reply(), reply.sample(), reply.training());
            return ResponseEntity.ok(new WorkoutChatResponse(
                    saved.getId(), reply.reply(), reply.training(), reply.recorded(), reply.sample()));
        } catch (GeminiException e) {
            log.warn("運動チャットに失敗しました: {}", e.getMessage());
            return aiError("AIが応答できませんでした。", e);
        }
    }

    @PostMapping("/calorie-estimate")
    public ResponseEntity<?> estimateCalories(@Validated @RequestBody CalorieEstimateRequest request) {
        if (geminiService.isUsingMock()) {
            // サンプルの数字を返すと本物の推定と見分けがつかないので、推定しないで手入力してもらう。
            return ResponseEntity.status(503).body(Map.of("error",
                    "AIが未接続のため推定できません。カロリーを手入力してください。"));
        }
        try {
            return ResponseEntity.ok(geminiService.estimateCalories(request));
        } catch (GeminiException e) {
            log.warn("カロリー推定に失敗しました: {}", e.getMessage());
            return aiError("カロリーを推定できませんでした。手入力もできます。", e);
        }
    }

    /**
     * 相談に付ける「これまでの記録」。体重は直近 {@link WeightLogService#CONTEXT_DAYS} 日、
     * 食事・運動は直近 {@link ActivityLogService#CONTEXT_DAYS} 日、さらに提案メニューの達成率と実施状況。
     */
    private ChatContext contextOf(LoginUser loginUser) {
        return new ChatContext(
                weightLogService.recentPoints(loginUser.getId()),
                activityLogService.recentPoints(loginUser.getId()),
                chatMenuCheckService.summary(loginUser.getId()));
    }

    /** ログイン中の本人のプロフィールを DB から組み立てる。未登録なら null。 */
    private ChatProfile profileOf(LoginUser loginUser) {
        Profile profile = profileService.find(loginUser.getId());
        return profile == null ? null
                : ChatProfile.of(profile, weightLogService.latestWeight(loginUser.getId()));
    }

    /**
     * AI が失敗したときの返り値。画面で「APIが使えないのか、それ以外か」が分かるよう原因を付ける。
     * reason / kind は {@link GeminiException.Reason} / {@link GeminiException.Kind} の名前。
     */
    private static ResponseEntity<Map<String, String>> aiError(String lead, GeminiException e) {
        var reason = e.getReason();
        return ResponseEntity.status(502).body(Map.of(
                "error", lead + "【" + e.summary() + "】" + reason.hint(),
                "reason", reason.name(),
                "kind", reason.kind().name()));
    }

    private static ResponseEntity<Map<String, String>> noProfile() {
        return ResponseEntity.badRequest().body(Map.of("error", "先にプロフィールを登録してください。"));
    }
}

