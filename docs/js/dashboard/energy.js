/* Adapt the journal's records to the existing daily calorie calculation. */
(function (root, factory) {
  if (typeof module === 'object' && module.exports)
    module.exports = factory(require('../daily-energy.js'));
  else root.JournalEnergy = factory(root.dailyEnergy);
})(typeof window === 'undefined' ? globalThis : window, function (dailyEnergy) {
  function estimate(profile, records, date) {
    return dailyEnergy.estimate(
      { ...profile, heightCm: profile.height },
      Object.entries(records).map(([day, record]) => ({ ...record, date: day })),
      date,
    );
  }

  function aggregate(profile, records, dates) {
    const daily = dates.map((date) => ({ date, ...estimate(profile, records, date) }));
    const available = daily.filter((day) => day.available);
    const total = available.length
      ? available.reduce((sum, day) => sum + day.totalCalories, 0)
      : null;
    return {
      daily,
      total,
      average: total === null ? null : total / available.length,
      days: available.length,
    };
  }

  return { estimate, aggregate, activities: dailyEnergy.activities };
});

