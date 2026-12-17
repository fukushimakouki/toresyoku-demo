/*
 * 日別の消費カロリーの概算。AI・通信・DOMには依存しない。
 * 式の出典と日常活動・歩数の重複を避ける扱いは README「消費カロリーの計算」を参照。
 */
(() => {
    "use strict";

    const activities = Object.freeze([
        "座って過ごすことが多い",
        "通学・買い物などで歩く",
        "立ち仕事や体を動かす仕事が多い"
    ]);
    const inRange = (value, min, max) => typeof value === "number"
        && Number.isFinite(value) && value >= min && value <= max;
    const dateKeyValid = value => typeof value === "string"
        && /^\d{4}-\d{2}-\d{2}$/.test(value)
        && Number.isFinite(Date.parse(`${value}T00:00:00Z`))
        && new Date(`${value}T00:00:00Z`).toISOString().slice(0, 10) === value;
    const itemCaloriesValid = item => inRange(item?.calories, 0, 100000);
    const sumCalories = items => items.reduce((sum, item) => sum + (itemCaloriesValid(item) ? item.calories : 0), 0);

    function estimate(profile, records, date) {
        profile = profile ?? {};
        const rows = Array.isArray(records) ? records : [];
        const day = rows.find(row => row.date === date);
        const meals = Array.isArray(day?.meals) ? day.meals : [];
        const workouts = Array.isArray(day?.workouts) ? day.workouts : [];
        const result = {
            available: false,
            reason: "",
            weightKg: null,
            weightDate: null,
            restingCalories: null,
            dailyCalories: null,
            walkingCalories: null,
            additionalWalkingCalories: null,
            workoutCalories: sumCalories(workouts),
            totalCalories: null,
            steps: day?.steps ?? null,
            activityFactor: null,
            intakeCalories: sumCalories(meals),
            hasIntake: meals.length > 0,
            intakeComplete: meals.length > 0 && meals.every(itemCaloriesValid),
            workoutComplete: workouts.every(itemCaloriesValid),
            balanceCalories: null
        };
        const unavailable = reason => ({ ...result, reason });

        if (!dateKeyValid(date)) return unavailable("計算する日付を選んでください。");
        if (!inRange(profile.heightCm, 100, 250)) return unavailable("身長を入力してください。");
        if (!Number.isInteger(profile.age) || !inRange(profile.age, 18, 90)) {
            return unavailable("消費カロリーの概算は18歳以上が対象です。プロフィールの年齢を確認してください。");
        }
        if (profile.gender !== "男性" && profile.gender !== "女性") {
            return unavailable("計算に使用する性別をプロフィールで設定してください。");
        }
        const activity = activities.indexOf(profile.activityLevel);
        if (activity < 0) return unavailable("普段の過ごし方を選択してください。");
        // 歩行を別計算するためのアプリ独自の係数。公的なPAL（歩行を含む）とは異なる。
        const factor = [1.2, 1.35, 1.5][activity];

        const weight = rows.filter(row => dateKeyValid(row.date) && row.date <= date && inRange(row.weight, 30, 200))
            .sort((a, b) => b.date.localeCompare(a.date))[0];
        if (!weight) return unavailable("選択した日、またはそれ以前の体重を記録してください。");
        if (result.steps !== null && (!Number.isInteger(result.steps) || !inRange(result.steps, 0, 100000))) {
            return unavailable("歩数は0〜100,000歩の整数で入力してください。");
        }

        result.weightKg = weight.weight;
        result.weightDate = weight.date;
        result.activityFactor = factor;
        result.restingCalories = 10 * weight.weight + 6.25 * profile.heightCm - 5 * profile.age
            + (profile.gender === "男性" ? 5 : -161);
        result.dailyCalories = result.restingCalories * factor;
        // 歩幅は身長×0.45、歩行は時速4km・3METsと仮定。安静分の1METを差し引く。
        result.walkingCalories = result.steps === null ? null
            : (3 - 1) * weight.weight * (result.steps * profile.heightCm * 0.45 / 100000 / 4);
        result.additionalWalkingCalories = result.walkingCalories ?? 0;
        result.totalCalories = result.dailyCalories + result.additionalWalkingCalories + result.workoutCalories;
        result.available = true;
        result.balanceCalories = result.intakeComplete && result.workoutComplete
            ? result.intakeCalories - result.totalCalories : null;
        return result;
    }

    const api = Object.freeze({ estimate, activities });
    if (typeof window !== "undefined") window.dailyEnergy = api;
    if (typeof module !== "undefined" && module.exports) module.exports = api;
})();

