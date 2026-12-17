/* Date-only ranges and journal aggregation, independent of the view. */
(function (root, factory) {
  const api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  else root.JournalMetrics = api;
})(typeof globalThis !== 'undefined' ? globalThis : this, () => {
  const nutrients = [
    { key: 'p', field: 'proteinG', label: 'たんぱく質', unit: 'g' },
    { key: 'f', field: 'fatG', label: '脂質', unit: 'g' },
    { key: 'c', field: 'carbohydratesG', label: '炭水化物', unit: 'g' },
    { key: 'fiber', field: 'fiberG', label: '食物繊維', unit: 'g' },
    { key: 'salt', field: 'saltG', label: '食塩相当量', unit: 'g' },
  ];
  const keys = { cal: 'calories', ...Object.fromEntries(nutrients.map((n) => [n.key, n.field])) };
  const date = (s) => new Date(s + 'T12:00:00Z');
  const iso = (d) => d.toISOString().slice(0, 10);
  const shift = (s, n) => {
    const d = date(s);
    d.setUTCDate(d.getUTCDate() + n);
    return iso(d);
  };
  function clock(now = new Date()) {
    const parts = new Intl.DateTimeFormat('en-CA', {
      timeZone: 'Asia/Tokyo',
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      hourCycle: 'h23',
    }).formatToParts(now);
    const p = Object.fromEntries(parts.map((x) => [x.type, x.value]));
    return { date: `${p.year}-${p.month}-${p.day}`, hour: Number(p.hour) };
  }
  function mealPeriod(now = new Date()) {
    const { hour } = clock(now);
    return hour >= 5 && hour < 11
      ? '朝食'
      : hour >= 11 && hour < 15
        ? '昼食'
        : hour >= 15 && hour < 18
          ? '間食'
          : '夕食';
  }
  function windowFor(anchor, period = 'week', today = clock().date) {
    let start = anchor,
      end = anchor;
    if (period === 'week') {
      start = shift(anchor, -((date(anchor).getUTCDay() + 6) % 7));
      end = shift(start, 6);
    }
    if (period === 'month') {
      start = anchor.slice(0, 7) + '-01';
      const d = date(start);
      d.setUTCMonth(d.getUTCMonth() + 1);
      d.setUTCDate(0);
      end = iso(d);
    }
    const through = end < today ? end : today,
      dates = [];
    for (let d = start; d <= through; d = shift(d, 1)) dates.push(d);
    return { period, start, end, through, dates };
  }
  function move(anchor, period, delta) {
    if (period !== 'month') return shift(anchor, delta * (period === 'week' ? 7 : 1));
    const d = date(anchor),
      day = d.getUTCDate();
    d.setUTCDate(1);
    d.setUTCMonth(d.getUTCMonth() + delta);
    const last = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + 1, 0)).getUTCDate();
    d.setUTCDate(Math.min(day, last));
    return iso(d);
  }
  const known = (v) =>
    v !== null && v !== undefined && v !== '' && Number.isFinite(Number(v)) && Number(v) >= 0;
  function calorieSegments(calories, goal) {
    const intake = Number.isFinite(Number(calories)) ? Math.max(0, Number(calories)) : 0;
    const target = Number(goal),
      hasGoal = Number.isFinite(target) && target > 0;
    if (!hasGoal)
      return {
        hasGoal: false,
        withinCalories: 0,
        excessCalories: 0,
        remainingCalories: 0,
        withinRatio: 0,
        excessRatio: 0,
        remainingRatio: 1,
      };
    const withinCalories = Math.min(intake, target),
      excessCalories = Math.max(0, intake - target),
      remainingCalories = Math.max(0, target - intake),
      scale = Math.max(intake, target);
    return {
      hasGoal,
      withinCalories,
      excessCalories,
      remainingCalories,
      withinRatio: withinCalories / scale,
      excessRatio: excessCalories / scale,
      remainingRatio: remainingCalories / scale,
    };
  }
  function aggregate(records, range) {
    const metrics = Object.fromEntries(
      [...Object.keys(keys), 'burn'].map((k) => [k, { total: null, average: null, days: 0 }]),
    );
    let mealDays = 0,
      workoutDays = 0;
    const daily = range.dates.map((day) => {
      const r = records[day] || {},
        meals = r.meals || [],
        workouts = r.workouts || [],
        row = { date: day };
      if (meals.length) mealDays++;
      if (workouts.length) workoutDays++;
      for (const k of Object.keys(metrics)) {
        const values = (k === 'burn' ? workouts : meals)
          .map((item) => item[k === 'burn' ? 'calories' : keys[k]])
          .filter(known);
        row[k] = values.length ? values.reduce((sum, v) => sum + Number(v), 0) : null;
        if (values.length) {
          metrics[k].total = (metrics[k].total ?? 0) + row[k];
          metrics[k].days++;
        }
      }
      return row;
    });
    for (const value of Object.values(metrics))
      if (value.days) value.average = value.total / value.days;
    return { ...range, metrics, daily, mealDays, workoutDays };
  }
  return { clock, mealPeriod, windowFor, move, aggregate, nutrients, calorieSegments };
});

