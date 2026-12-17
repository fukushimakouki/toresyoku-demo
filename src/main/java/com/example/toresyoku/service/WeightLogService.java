package com.example.toresyoku.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;

import com.example.toresyoku.dto.ChatContext;
import com.example.toresyoku.entity.WeightLog;
import com.example.toresyoku.mapper.WeightLogMapper;

/**
 * 体重記録の参照。AI相談チャットの文脈づくりと最新体重の取得に使う。
 */
@Service
public class WeightLogService {

    /** プロンプトに載せる件数。2週間分あれば増減の向きは伝わる。多すぎても指示が薄まる。 */
    public static final int CONTEXT_DAYS = 14;

    private final WeightLogMapper weightLogMapper;

    public WeightLogService(WeightLogMapper weightLogMapper) {
        this.weightLogMapper = weightLogMapper;
    }

    /** 一番新しい記録の体重。1件も無ければ null。 */
    public Double latestWeight(Long userId) {
        WeightLog latest = weightLogMapper.findLatest(userId);
        return latest == null ? null : latest.getWeightKg();
    }

    /** その日の記録。無ければ null。 */
    public WeightLog onDate(Long userId, LocalDate date) {
        return weightLogMapper.findByDate(userId, date);
    }

    /** プロンプトに載せる体重推移。古い順。記録が無ければ空。 */
    public List<ChatContext.WeightPoint> recentPoints(Long userId) {
        return weightLogMapper.findRecent(userId, CONTEXT_DAYS).stream()
                .map(l -> new ChatContext.WeightPoint(l.getLoggedOn(), l.getWeightKg()))
                .toList();
    }
}

