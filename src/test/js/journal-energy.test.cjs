const { test } = require('node:test');
const assert = require('node:assert/strict');
const energy = require('../../main/resources/static/js/dashboard/energy.js');
const profile = { height: 170, age: 20, gender: '男性', activityLevel: energy.activities[0] };
const records = {
 '2026-10-26': { weight: 60, steps: 10000, meals: [{calories: 2100}], workouts: [{calories: 200}] },
 '2026-10-27': { weight: null, steps: 0, meals: [{calories: null}], workouts: [] },
 '2026-10-29': { weight: 100, steps: null, meals: [], workouts: [] }
};

test('journal estimate keeps the existing formula and uses past weight only', () => {
 const result = energy.estimate(profile, records, '2026-10-26');
 assert.equal(result.totalCalories, 2310.5);
 assert.equal(result.walkingCalories, 229.5);
 assert.equal(result.balanceCalories, -210.5);
 assert.equal(energy.estimate(profile, records, '2026-10-27').weightKg, 60);
 assert.equal(energy.estimate(profile, records, '2026-10-25').available, false);
});

test('period estimates exclude unavailable days and keep missing intake distinct from zero', () => {
 const result = energy.aggregate(profile, records, ['2026-10-25','2026-10-26','2026-10-27']);
 assert.equal(result.days, 2);
 assert.equal(result.total, 4191.5);
 assert.equal(result.average, 2095.75);
 assert.equal(result.daily[0].totalCalories, null);
 assert.equal(result.daily[1].balanceCalories, -210.5);
 assert.equal(result.daily[2].walkingCalories, 0);
 assert.equal(result.daily[2].balanceCalories, null);
 const missing = energy.aggregate({...profile,activityLevel:''},records,['2026-10-26']);
 assert.deepEqual([missing.total,missing.average,missing.days],[null,null,0]);
});

test('changing profile settings recalculates estimates without changing recorded data', () => {
 const before = structuredClone(records);
 const seated = energy.estimate(profile,records,'2026-10-27');
 const active = energy.estimate({...profile,activityLevel:energy.activities[2]},records,'2026-10-27');
 assert.ok(active.totalCalories > seated.totalCalories);
 assert.deepEqual(records,before);
});

