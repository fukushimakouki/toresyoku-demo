const test = require('node:test');
const assert = require('node:assert/strict');
const { estimate, activities } = require('../../main/resources/static/js/daily-energy.js');

const profile = { heightCm: 170, age: 20, gender: '男性', activityLevel: activities[0] };
const date = '2026-10-28';
const record = overrides => ({ date, weight: 60, steps: null, meals: [{ calories: 2000 }], workouts: [], ...overrides });

test('resting energy and non-walking daily activity use height, weight, age, sex and lifestyle', () => {
    const seated = estimate(profile, [record()], date);
    assert.equal(seated.restingCalories, 1567.5);
    assert.equal(seated.dailyCalories, 1881);
    assert.equal(seated.totalCalories, 1881);
    assert.equal(seated.balanceCalories, 119);
    assert.equal(estimate({ ...profile, gender: '女性' }, [record()], date).restingCalories, 1401.5);
    assert.equal(estimate({ ...profile, heightCm: 180 }, [record()], date).restingCalories, 1630);
    assert.equal(estimate(profile, [record({ weight: 70 })], date).restingCalories, 1667.5);
    assert.equal(estimate({ ...profile, activityLevel: activities[1] }, [record()], date).dailyCalories, 2116.125);
    assert.equal(estimate({ ...profile, activityLevel: activities[2] }, [record()], date).dailyCalories, 2351.25);
});

test('every step contributes net walking calories, with rest counted once', () => {
    const walked = estimate(profile, [record({ steps: 10000, workouts: [{ calories: 200 }] })], date);
    assert.equal(walked.walkingCalories, 229.5);
    assert.equal(walked.additionalWalkingCalories, 229.5);
    assert.equal(walked.totalCalories, 2310.5);
    const longWalk = estimate(profile, [record({ steps: 40000, workouts: [{ calories: 200 }] })], date);
    assert.equal(longWalk.walkingCalories, 918);
    assert.equal(longWalk.additionalWalkingCalories, 918);
    assert.equal(longWalk.totalCalories, 2999);
    const shortWalk = estimate(profile, [record({ steps: 1000 })], date);
    assert.ok(shortWalk.totalCalories > estimate(profile, [record({ steps: 0 })], date).totalCalories);
    assert.equal(estimate(profile, [record({ steps: 0 })], date).walkingCalories, 0);
    assert.equal(estimate(profile, [record()], date).walkingCalories, null);
});

test('uses the most recent recorded weight on or before the selected date', () => {
    const records = [record({ date: '2026-10-29', weight: 100 }), record({ date: '2026-10-20', weight: 70 }),
        record({ date: '2026-10-27', weight: 61 }), record({ weight: null })];
    const result = estimate(profile, records, date);
    assert.equal(result.weightKg, 61);
    assert.equal(result.weightDate, '2026-10-27');
    assert.equal(estimate(profile, [record({ date: '2026-10-29' })], date).available, false);
});

test('missing or invalid settings never become a zero-calorie total', () => {
    for (const changes of [{ heightCm: null }, { heightCm: NaN }, { activityLevel: null }, { age: 17 },
        { age: null }, { age: 20.5 }, { gender: 'その他' }]) {
        const result = estimate({ ...profile, ...changes }, [record()], date);
        assert.equal(result.available, false);
        assert.equal(result.totalCalories, null);
        assert.ok(result.reason);
    }
    for (const steps of [-1, 1.5, 100001, Infinity, '1000']) {
        assert.equal(estimate(profile, [record({ steps })], date).available, false);
    }
    for (const invalidDate of ['2026-02-30', 'invalid', null]) {
        assert.equal(estimate(profile, [record()], invalidDate).available, false);
    }
});

test('blank and partial intake do not produce an apparent calorie deficit', () => {
    for (const meals of [[], [{ calories: null }], [{ calories: 100 }, { calories: null }]]) {
        const result = estimate(profile, [record({ meals })], date);
        assert.equal(result.available, true);
        assert.equal(result.intakeComplete, false);
        assert.equal(result.balanceCalories, null);
    }
    const zero = estimate(profile, [record({ meals: [{ calories: 0 }] })], date);
    assert.equal(zero.intakeComplete, true);
    assert.equal(zero.balanceCalories, -1881);
    const partialWorkout = estimate(profile, [record({ workouts: [{ calories: null }, { calories: 100 }] })], date);
    assert.equal(partialWorkout.workoutComplete, false);
    assert.equal(partialWorkout.workoutCalories, 100);
    assert.equal(partialWorkout.balanceCalories, null);
});

test('baseline coefficients exclude walking and are independent of public PAL age bands', () => {
    assert.equal(estimate({ ...profile, age: 65, activityLevel: activities[1] }, [record()], date).activityFactor, 1.35);
    assert.equal(estimate({ ...profile, age: 74, activityLevel: activities[2] }, [record()], date).activityFactor, 1.5);
    assert.equal(estimate({ ...profile, age: 75 }, [record()], date).activityFactor, 1.2);
});

