/* DB-backed transport and the small mapping between API names and journal UI names. */
(function (root, factory) {
    const api = factory();
    if (typeof module === 'object' && module.exports) module.exports = api;
    else root.JournalApi = api;
})(typeof window === 'undefined' ? globalThis : window, function () {
    const nutrientFields = ['proteinG', 'fatG', 'carbohydratesG', 'fiberG', 'saltG'];

    function profileToUi(profile = {}) {
        return {
            name: profile.displayName || '', age: profile.age ?? null,
            gender: profile.gender || '', height: profile.heightCm ?? null,
            goal: profile.goal || '', environment: profile.environment || '',
            allergy: profile.allergy || '', targetWeight: profile.targetWeightKg ?? null,
            targetDate: profile.targetDate || '', targetCalories: profile.targetCalories ?? null,
            activityLevel: profile.activityLevel || ''
        };
    }

    function recordToUi(day) {
        return {
            weight: day.weight ?? null,
            steps: day.steps ?? null,
            meals: (day.meals || []).map(item => ({ ...item, mealType: item.mealType || '' })),
            workouts: (day.workouts || []).map(item => ({ ...item }))
        };
    }

    function serializeDay(date, day) {
        const item = (row, meal) => ({
            id: row.id ?? null, name: row.name.trim(), calories: row.calories ?? null,
            ...(meal ? {
                mealType: row.mealType || null,
                ...Object.fromEntries(nutrientFields.map(field => [field, row[field] ?? null]))
            } : {})
        });
        return {
            date, weight: day.weight ?? null, steps: day.steps ?? null,
            meals: day.meals.map(row => item(row, true)),
            workouts: day.workouts.map(row => item(row, false))
        };
    }

    function menuFromReply(topic, reply) {
        if (topic === 'meal') {
            return [['breakfast', '朝食'], ['lunch', '昼食'], ['dinner', '夕食']]
                .filter(([key]) => reply.meal?.[key]?.trim())
                .map(([key, type]) => ({
                    key,
                    name: reply.meal[key].trim(),
                    type,
                    detail: '',
                    calories: reply.meal?.[key + 'Calories'] ?? null
                }));
        }
        return (reply.training || [])
            .map((row, index) => ({ row, index }))
            .filter(({ row }) => row?.name?.trim())
            .map(({ row, index }) => ({
                key: String(index),
                name: row.name.trim(),
                detail: [row.sets, row.note].filter(Boolean).join(' ／ '),
                recommendedSets: row.recommendedSets ?? null,
                caloriesPerSet: row.caloriesPerSet ?? null
            }));
    }

    function chatToUi(topic, rows) {
        return rows.flatMap(row => [
            { role: 'user', text: row.message },
            {
                role: 'ai',
                exchangeId: row.id ?? null,
                text: row.reply,
                sample: row.sample,
                menu: menuFromReply(topic, row),
                checkState: row.checkState || null
            }
        ]);
    }

    function create(config, request) {
        async function json(url, options = {}) {
            const response = await request(url, { cache: 'no-store', ...options });
            let body;
            try { body = await response.json(); }
            catch { throw new Error('応答を読み取れませんでした。再読み込みしてお試しください。'); }
            if (!response.ok) {
                throw new Error(body.error || body.detail || (response.status === 409
                    ? '記録が変更されています。再読み込みしてから保存してください。'
                    : '保存できませんでした。入力内容を確認してもう一度お試しください。'));
            }
            return body;
        }
        const put = (url, body) => json(url, {
            method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body)
        });
        const post = (url, body) => json(url, {
            method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body)
        });
        return {
            async records() {
                const rows = await json(config.recordsUrl);
                return Object.fromEntries(rows.map(row => [row.date, recordToUi(row)]));
            },
            async saveDay(date, day) {
                return recordToUi(await put(config.recordsUrl, serializeDay(date, day)));
            },
            async profile() { return profileToUi(await json(config.profileUrl)); },
            async saveProfile(profile) {
                const saved = await put(config.profileUrl, {
                    displayName: profile.name.trim(), age: profile.age, gender: profile.gender,
                    heightCm: profile.height, goal: profile.goal, environment: profile.environment,
                    allergy: profile.allergy.trim(), targetWeightKg: profile.targetWeight,
                    targetDate: profile.targetDate || null, targetCalories: profile.targetCalories,
                    activityLevel: profile.activityLevel || null
                });
                return profileToUi(saved);
            },
            history(topic) { return json(config.historyUrls[topic]); },
            chat(topic, message, generateMenu) { return post(config.chatUrls[topic], { message, generateMenu }); },
            achievementSummary() { return json(config.chatChecksUrl + '/summary'); },
            saveMenuCheck(exchangeId, doneKeys, actualSets = {}) {
                return put(`${config.chatChecksUrl}/${exchangeId}`, { doneKeys, actualSets });
            },
            estimate(kind, description, weightKg) {
                return post(config.estimateUrl, { type: kind, description, weightKg: weightKg ?? null });
            }
        };
    }
    return { create, profileToUi, recordToUi, serializeDay, menuFromReply, chatToUi };
});

