package com.example.toresyoku.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.toresyoku.dto.ChatMenuCheckState;
import com.example.toresyoku.dto.ChatRequest;
import com.example.toresyoku.dto.SuggestionResponse;
import com.example.toresyoku.entity.ChatExchange;
import com.example.toresyoku.mapper.ChatExchangeMapper;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * ダッシュボードのチャットの会話を保存し、画面の表示と AI の文脈に使う。
 *
 * <p>AI に渡す会話は画面から受け取らず、ここで DB から読む（画面の値は書き換えられるため）。
 */
@Service
public class ChatHistoryService {

    /** 画面を開いたときに出す会話の数。古いものは画面に出さない（DB には残る）。 */
    public static final int SHOW_LIMIT = 50;

    /** 次の相談で AI に渡す会話の数（往復）。多いほどプロンプトが長くなり、無料枠と応答時間を食う。 */
    public static final int CONTEXT_LIMIT = 6;

    private final ChatExchangeMapper chatExchangeMapper;
    private final ChatMenuCheckService chatMenuCheckService;
    private final ObjectMapper objectMapper;

    public ChatHistoryService(
            ChatExchangeMapper chatExchangeMapper,
            ChatMenuCheckService chatMenuCheckService,
            ObjectMapper objectMapper) {
        this.chatExchangeMapper = chatExchangeMapper;
        this.chatMenuCheckService = chatMenuCheckService;
        this.objectMapper = objectMapper;
    }

    /**
     * 画面に出す会話1往復。meal / training は返答に献立・運動が含まれていたときだけ入る
     * （画面で参考動画の検索や実施チェックに使う）。
     */
    public record Item(
            long id, String message, String reply, boolean sample,
            SuggestionResponse.Meal meal, List<SuggestionResponse.Training> training,
            ChatMenuCheckState checkState) {
    }

    /** 画面に出す会話。古い順。 */
    @Transactional(readOnly = true)
    public List<Item> list(Long userId, String topic) {
        List<ChatExchange> exchanges = oldestFirst(chatExchangeMapper.findLatest(userId, topic, SHOW_LIMIT));
        List<Long> menuIds = exchanges.stream()
                .filter(e -> e.getMenuJson() != null)
                .map(ChatExchange::getId)
                .toList();
        Map<Long, ChatMenuCheckState> states = chatMenuCheckService.statesByExchangeIds(userId, menuIds);
        return exchanges.stream()
                .map(e -> toItem(e, states.getOrDefault(e.getId(), ChatMenuCheckState.UNRECORDED)))
                .toList();
    }

    /** 次の相談で AI に渡す直近の会話。古い順に「相談→返答」と並べる。 */
    @Transactional(readOnly = true)
    public List<ChatRequest.Message> context(Long userId, String topic) {
        List<ChatRequest.Message> messages = new ArrayList<>();
        for (ChatExchange exchange : oldestFirst(chatExchangeMapper.findLatest(userId, topic, CONTEXT_LIMIT))) {
            messages.add(new ChatRequest.Message("user", exchange.getMessage()));
            messages.add(new ChatRequest.Message("assistant", exchange.getReply()));
        }
        return messages;
    }

    /**
     * @param menu 返答に含まれた献立（{@link SuggestionResponse.Meal}）か運動（Training のリスト）。無ければ null
     */
    @Transactional
    public ChatExchange save(Long userId, String topic, String message, String reply, boolean sample, Object menu) {
        ChatExchange row = new ChatExchange();
        row.setUserId(userId);
        row.setTopic(topic);
        row.setMessage(message);
        row.setReply(reply);
        row.setSample(sample);
        row.setMenuJson(menu == null ? null : objectMapper.writeValueAsString(menu));
        chatExchangeMapper.insert(row);
        return row;
    }

    private Item toItem(ChatExchange exchange, ChatMenuCheckState checkState) {
        SuggestionResponse.Meal meal = null;
        List<SuggestionResponse.Training> training = null;
        if (exchange.getMenuJson() != null) {
            if (ChatExchange.TOPIC_MEAL.equals(exchange.getTopic())) {
                meal = objectMapper.readValue(exchange.getMenuJson(), SuggestionResponse.Meal.class);
            } else {
                training = objectMapper.readValue(exchange.getMenuJson(),
                        new TypeReference<List<SuggestionResponse.Training>>() { });
            }
        }
        return new Item(exchange.getId(), exchange.getMessage(), exchange.getReply(), exchange.isSample(),
                meal, training, checkState);
    }

    private static List<ChatExchange> oldestFirst(List<ChatExchange> newestFirst) {
        return new ArrayList<>(newestFirst).reversed();
    }
}

