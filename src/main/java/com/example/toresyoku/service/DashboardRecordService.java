package com.example.toresyoku.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.toresyoku.dto.DailyRecord;
import com.example.toresyoku.dto.AiActivityRecord;
import com.example.toresyoku.entity.ActivityLog;
import com.example.toresyoku.entity.StepLog;
import com.example.toresyoku.entity.WeightLog;
import com.example.toresyoku.mapper.ActivityLogMapper;
import com.example.toresyoku.mapper.StepLogMapper;
import com.example.toresyoku.mapper.UserMapper;
import com.example.toresyoku.mapper.WeightLogMapper;

/**
 * ダッシュボード（/dashboard）の記録を、日付ごとの形（{@link DailyRecord}）で読み書きする。
 *
 * <p>保存先は記録画面（/logs, /weight）と同じ activity_log / weight_log。
 * どちらの画面で入れても、もう片方に出る。
 */
@Service
public class DashboardRecordService {

    private final ActivityLogMapper activityLogMapper;
    private final WeightLogMapper weightLogMapper;
    private final StepLogMapper stepLogMapper;
    private final UserMapper userMapper;

    public DashboardRecordService(
            ActivityLogMapper activityLogMapper, WeightLogMapper weightLogMapper, UserMapper userMapper,
            StepLogMapper stepLogMapper) {
        this.activityLogMapper = activityLogMapper;
        this.weightLogMapper = weightLogMapper;
        this.stepLogMapper = stepLogMapper;
        this.userMapper = userMapper;
    }

    /** 全期間の記録を日付ごとにまとめる。古い日付から。記録の無い日は含めない。 */
    @Transactional(readOnly = true)
    public List<DailyRecord> all(Long userId) {
        return group(weightLogMapper.findAll(userId), activityLogMapper.findAllByUser(userId),
                stepLogMapper.findAll(userId));
    }

    /**
     * 1日分をまるごと保存する。送られてこなかった行は画面で消されたものとして DB からも消す。
     * 名前・カロリー・食事区分・栄養素は画面に出しているので書き換える。
     * 量・時間・メモなどの詳細は画面に出していないので、既存の行では書き換えずに残す。
     *
     * @return 保存後のその日の記録
     */
    @Transactional
    public DailyRecord save(Long userId, DailyRecord day) {
        // 同じユーザーの保存を1つずつ順番に通す。2つのタブから同時に押されても行が重複・消失しないように。
        userMapper.lockById(userId);

        saveItems(userId, day.date(), ActivityLog.KIND_MEAL, day.meals());
        saveItems(userId, day.date(), ActivityLog.KIND_TRAINING, day.workouts());
        if (day.weight() == null) {
            weightLogMapper.deleteByUserAndDate(userId, day.date());
        } else {
            weightLogMapper.upsert(userId, day.date(), day.weight());
        }
        if (day.steps() == null) {
            stepLogMapper.deleteByUserAndDate(userId, day.date());
        } else {
            stepLogMapper.upsert(userId, day.date(), day.steps());
        }

        WeightLog weight = weightLogMapper.findByDate(userId, day.date());
        StepLog steps = stepLogMapper.findByDate(userId, day.date());
        List<ActivityLog> activities = new ArrayList<>();
        activities.addAll(activityLogMapper.findByRange(
                userId, ActivityLog.KIND_MEAL, day.date(), day.date(), ActivityLogService.LIST_LIMIT));
        activities.addAll(activityLogMapper.findByRange(
                userId, ActivityLog.KIND_TRAINING, day.date(), day.date(), ActivityLogService.LIST_LIMIT));
        activities.sort((a, b) -> Long.compare(a.getId(), b.getId()));
        return group(weight == null ? List.of() : List.of(weight), activities,
                steps == null ? List.of() : List.of(steps)).stream()
                .findFirst()
                .orElse(new DailyRecord(day.date(), null, List.of(), List.of()));
    }

    /**
     * AIチャットで「記録して」と頼まれた実績を追記する。
     * 既存行を送り直す通常の保存とは分け、同じ日の手入力済み記録を消さない。
     */
    @Transactional
    public void addFromAi(Long userId, String kind, List<AiActivityRecord> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        userMapper.lockById(userId);
        boolean meal = ActivityLog.KIND_MEAL.equals(kind);
        for (AiActivityRecord record : records) {
            ActivityLog row = new ActivityLog();
            row.setUserId(userId);
            row.setKind(kind);
            row.setRecordedOn(record.date());
            row.setTitle(record.name());
            row.setDetail("AIチャットから記録");
            row.setCalories(record.calories());
            row.setMealType(meal ? record.mealType() : null);
            activityLogMapper.insert(row);
        }
    }

    private void saveItems(Long userId, LocalDate date, String kind, List<DailyRecord.Item> items) {
        Set<Long> existing = new HashSet<>(activityLogMapper.findIdsByDate(userId, kind, date));
        Set<Long> kept = new HashSet<>();
        boolean meal = ActivityLog.KIND_MEAL.equals(kind);
        for (DailyRecord.Item item : items) {
            if (!meal && item.hasMealDetails()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "食事区分と栄養素は食事にだけ入力できます。");
            }
            ActivityLog row = new ActivityLog();
            row.setUserId(userId);
            row.setKind(kind);
            row.setRecordedOn(date);
            row.setTitle(item.name().strip());
            row.setDetail("");
            row.setCalories(item.calories());
            row.setMealType(item.mealType());
            row.setProteinG(item.proteinG());
            row.setFatG(item.fatG());
            row.setCarbohydratesG(item.carbohydratesG());
            row.setFiberG(item.fiberG());
            row.setSaltG(item.saltG());
            if (item.id() == null) {
                activityLogMapper.insert(row);
                continue;
            }
            // 他の日・他人の行の id や、同じ id の2重送信は受け付けない（別タブで編集された場合など）。
            if (!existing.contains(item.id()) || !kept.add(item.id())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "記録が変更されています。画面を再読み込みしてください。");
            }
            row.setId(item.id());
            activityLogMapper.updateFromDashboard(row);
        }
        existing.removeAll(kept);
        for (Long id : existing) {
            activityLogMapper.delete(userId, kind, id);
        }
    }

    private static List<DailyRecord> group(
            List<WeightLog> weights, List<ActivityLog> activities, List<StepLog> steps) {
        Map<LocalDate, Double> weightByDate = new TreeMap<>();
        Map<LocalDate, Integer> stepsByDate = new TreeMap<>();
        Map<LocalDate, List<DailyRecord.Item>> meals = new TreeMap<>();
        Map<LocalDate, List<DailyRecord.Item>> workouts = new TreeMap<>();
        Set<LocalDate> dates = new TreeSet<>();

        for (WeightLog w : weights) {
            weightByDate.put(w.getLoggedOn(), w.getWeightKg());
            dates.add(w.getLoggedOn());
        }
        for (StepLog step : steps) {
            stepsByDate.put(step.getLoggedOn(), step.getSteps());
            dates.add(step.getLoggedOn());
        }
        for (ActivityLog a : activities) {
            var item = new DailyRecord.Item(a.getId(), a.getTitle(), a.getCalories(), a.getMealType(),
                    a.getProteinG(), a.getFatG(), a.getCarbohydratesG(), a.getFiberG(), a.getSaltG());
            (a.isMeal() ? meals : workouts).computeIfAbsent(a.getRecordedOn(), d -> new ArrayList<>()).add(item);
            dates.add(a.getRecordedOn());
        }
        return dates.stream()
                .map(d -> new DailyRecord(d, weightByDate.get(d),
                        meals.getOrDefault(d, List.of()), workouts.getOrDefault(d, List.of()), stepsByDate.get(d)))
                .toList();
    }
}

