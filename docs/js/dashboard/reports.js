/* Weekly/monthly views share the existing record store and date selection. */
window.ReviewReports = (() => {
  const periodLabel = { day: '日', week: '週', month: '月' };
  const range = () => JournalMetrics.windowFor(state.date, state.reviewPeriod, TODAY);
  const stats = (selected = range()) => {
    const s = JournalMetrics.aggregate(data.records, selected),
      energy = JournalEnergy.aggregate(data.profile, data.records, selected.dates);
    s.metrics.burn = energy;
    s.daily = s.daily.map((day, i) => ({
      ...day,
      burn: energy.daily[i].totalCalories,
      balance: energy.daily[i].balanceCalories,
    }));
    return s;
  };
  const measure = () => (state.reviewPeriod === 'day' ? 'total' : state.reviewMeasure);
  const value = (m, mode = measure()) => (m[mode] == null ? '—' : fmt(m[mode]));
  const short = (s) => dayDate(s).toLocaleDateString('ja-JP', { month: 'numeric', day: 'numeric' });
  function navigation() {
    const r = range(),
      current = JournalMetrics.windowFor(TODAY, state.reviewPeriod, TODAY),
      isCurrent = r.start === current.start;
    const label =
      state.reviewPeriod === 'day'
        ? dateText(state.date)
        : state.reviewPeriod === 'month'
          ? ym(state.date)
          : `${dayDate(r.start).getFullYear()}年 ${short(r.start)}〜${short(r.end)}`;
    return `<div class="report-date-navigation"><div class="day-controls"><button class="icon-button" data-action="review-prev" aria-label="前の${periodLabel[state.reviewPeriod]}">${icon('chevron-left')}</button><button class="report-date-label" data-action="calendar" aria-label="${label}。カレンダーで日付を選ぶ">${icon('calendar')}<span>${label}</span></button><button class="icon-button" data-action="review-next" aria-label="次の${periodLabel[state.reviewPeriod]}" ${isCurrent ? 'disabled' : ''}>${icon('chevron-right')}</button></div>${!isCurrent ? `<button class="text-button" data-action="review-today">${state.reviewPeriod === 'day' ? '今日' : state.reviewPeriod === 'week' ? '今週' : '今月'}に戻る</button>` : ''}</div>`;
  }
  function controls() {
    return `<div class="report-controls"><div class="segmented report-period" role="group" aria-label="集計する期間">${Object.entries(
      periodLabel,
    )
      .map(
        ([k, label]) =>
          `<button data-action="review-period" data-value="${k}" class="${k === state.reviewPeriod ? 'selected' : ''}" aria-pressed="${k === state.reviewPeriod}">${label}</button>`,
      )
      .join('')}</div>${
      state.reviewPeriod !== 'day'
        ? `<div class="segmented report-measure" role="group" aria-label="集計の表示方法">${[
            ['total', '合計'],
            ['average', '1日平均'],
          ]
            .map(
              ([k, label]) =>
                `<button data-action="review-measure" data-value="${k}" class="${k === state.reviewMeasure ? 'selected' : ''}" aria-pressed="${k === state.reviewMeasure}">${label}</button>`,
            )
            .join('')}</div>`
        : '<span class="report-control-hint">一日の記録</span>'
    }</div>`;
  }
  function coverage(s) {
    return `<p class="report-coverage">${state.reviewPeriod === 'day' ? '選択した日' : `${short(s.start)}〜${short(s.through)}の${s.dates.length}日間`}<span>食事 ${s.mealDays}日 · 運動 ${s.workoutDays}日</span></p>`;
  }
  function note() {
    return `<p class="report-method">${measure() === 'average' ? '1日平均は、各項目の値を記録した日数で計算。未記録日は除外します。' : '入力された値のみ合計。未入力のカロリー・栄養素は含みません。'}</p>`;
  }
  function calorieCard(label, m, kind) {
    return `<article class="report-energy-card ${kind}"><span>${icon(kind === 'intake' ? 'utensils' : 'flame')}${label}</span><strong>${value(m)}<small>kcal${measure() === 'average' ? '/日' : ''}</small></strong><p>${m.days ? `${m.days}日分の${kind === 'burn' ? '推定' : '記録'}` : 'まだ値がありません'}${m.days ? `<b>${measure() === 'average' ? '合計 ' + value(m, 'total') + ' kcal' : '1日平均 ' + value(m, 'average') + ' kcal'}</b>` : ''}</p></article>`;
  }
  function chart(s) {
    const days = s.daily,
      w = 620,
      h = 185,
      l = 39,
      r = 12,
      top = 16,
      bottom = 31,
      W = w - l - r,
      H = h - top - bottom;
    const known = days.some((d) => d.cal != null || d.burn != null);
    if (!known) return '<p class="report-empty">この期間のカロリー記録はありません。</p>';
    const max =
        Math.max(
          1,
          Number(data.profile.targetCalories) || 0,
          ...days.flatMap((d) => [d.cal || 0, d.burn || 0]),
        ) * 1.15,
      step = W / days.length,
      bw = Math.min(17, step * 0.31),
      y = (v) => top + H - (v / max) * H;
    return `<svg class="chart report-chart" viewBox="0 0 ${w} ${h}" role="img" aria-label="${days.length}日間の摂取カロリーと一日の推定消費カロリー。詳しい数値は下の日別一覧で確認できます。">${[0, 0.5, 1].map((f) => `<line class="chart-grid" x1="${l}" x2="${w - r}" y1="${y(max * f)}" y2="${y(max * f)}"/><text x="0" y="${y(max * f) + 4}">${fmt(Math.round(max * f))}</text>`).join('')}${data.profile.targetCalories ? `<line x1="${l}" x2="${w - r}" y1="${y(data.profile.targetCalories)}" y2="${y(data.profile.targetCalories)}" stroke="#8b8b86" stroke-dasharray="4 4"/>` : ''}${days
      .map((d, i) => {
        const x = l + step * (i + 0.5);
        return `${d.cal == null ? '' : `<rect x="${x - bw - 1}" y="${y(d.cal)}" width="${bw}" height="${H + top - y(d.cal)}" rx="2" fill="var(--orange)"><title>${dateText(d.date)}：摂取 ${fmt(d.cal)} kcal</title></rect>`}${d.burn == null ? '' : `<rect x="${x + 1}" y="${y(d.burn)}" width="${bw}" height="${H + top - y(d.burn)}" rx="2" fill="var(--purple)"><title>${dateText(d.date)}：推定消費 ${fmt(Math.round(d.burn))} kcal</title></rect>`}${i === 0 || i === days.length - 1 || i % Math.max(1, Math.ceil(days.length / 7)) === 0 ? `<text x="${x}" y="${h - 6}" text-anchor="middle">${short(d.date)}</text>` : ''}`;
      })
      .join('')}</svg>`;
  }
  function history(s) {
    return `<div class="table-scroll dashboard-table report-history"><table><caption class="sr-only">期間内のカロリー記録。単位はkcal。未入力・計算できない値は横線で表示します。</caption><thead><tr><th>日付</th><th>摂取</th><th>推定消費</th><th>摂取 − 消費</th></tr></thead><tbody>${s.daily
      .slice()
      .reverse()
      .map(
        (d) =>
          `<tr><td><button class="table-action" data-action="select-date" data-date="${d.date}">${dateText(d.date)}</button></td><td>${d.cal == null ? '—' : fmt(d.cal)}</td><td>${d.burn == null ? '—' : fmt(Math.round(d.burn))}</td><td>${d.balance == null ? '—' : (d.balance > 0 ? '+' : '') + fmt(Math.round(d.balance))}</td></tr>`,
      )
      .join('')}</tbody></table></div>`;
  }
  function calories() {
    const s = stats(),
      daily = state.reviewPeriod === 'day';
    const main = daily
      ? calorieBalancePanel()
      : `<section class="panel"><div class="panel-heading"><h2>${icon('flame')}${state.reviewPeriod === 'week' ? '一週間' : '一か月'}のカロリー <small class="report-heading-tag">${measure() === 'average' ? '1日平均' : '合計'}</small></h2></div>${coverage(s)}<div class="report-energy-grid">${calorieCard('摂取カロリー', s.metrics.cal, 'intake')}${calorieCard('一日の推定消費', s.metrics.burn, 'burn')}</div><p class="report-method">摂取は入力された値のみ集計。推定消費は日常消費・歩行・運動を合計し、体重などの条件がそろう日を集計します。${measure() === 'average' ? '1日平均は、摂取は値の記録日数、消費は計算できた日数で割ります。' : ''}</p><p class="form-note">歩数未入力の日は歩行分を含みません。カロリー未入力の運動は含まない暫定値です。</p><button class="text-button" data-action="profile">${icon('settings')}計算の設定</button></section>`;
    const chartStats = daily
      ? stats({ ...s, dates: Array.from({ length: 7 }, (_, i) => shift(state.date, i - 6)) })
      : s;
    return `${main}<details class="detail-disclosure" id="review-details" ${state.reviewDetailsOpen ? 'open' : ''}><summary>日ごとのカロリー・履歴を見る ${icon('chevron-right')}</summary><div class="disclosure-content"><div class="panel-heading"><h2>カロリーの推移</h2><span class="muted">${daily ? '選択日までの7日間' : short(s.start) + '〜' + short(s.through)}</span></div><div class="chart-legend"><span class="legend orange">摂取</span><span class="legend purple">推定消費</span>${data.profile.targetCalories ? '<span class="legend target">1日の摂取目標</span>' : ''}</div>${chart(chartStats)}${history(chartStats)}<p class="form-note">単位：kcal ／ — は未入力、または計算に必要な情報が不足しています。食事の記録途中は、一日の収支とは異なります。</p></div></details>`;
  }
  function nutrition() {
    const s = stats(),
      m = s.metrics,
      macros = [
        ['たんぱく質', 'p', 'P', 'var(--green)', 4],
        ['脂質', 'f', 'F', '#d39843', 9],
        ['炭水化物', 'c', 'C', '#666763', 4],
      ],
      energy = macros.reduce((sum, x) => sum + (m[x[1]].total || 0) * x[4], 0);
    let offset = 0;
    const ratios = macros.map((x) => (energy ? ((m[x[1]].total || 0) * x[4]) / energy : 0)),
      arcs = ratios
        .map((v, i) => {
          const o = offset;
          offset += v * 326.7;
          return v
            ? `<circle cx="66" cy="66" r="52" fill="none" stroke="${macros[i][3]}" stroke-width="11" stroke-dasharray="${Math.max(0, v * 326.7 - 4)} ${326.7 - Math.max(0, v * 326.7 - 4)}" stroke-dashoffset="${-o}" stroke-linecap="round"/>`
            : '';
        })
        .join('');
    const title =
      state.reviewPeriod === 'day' ? '一日' : state.reviewPeriod === 'week' ? '一週間' : '一か月';
    const fields = [
      { key: 'cal', label: '摂取カロリー', unit: 'kcal' },
      ...JournalMetrics.nutrients,
    ];
    return `<section class="panel report-nutrition"><div class="panel-heading"><h2>${title}の栄養バランス</h2><span class="report-heading-tag">${measure() === 'average' ? '1日平均' : '合計'}</span></div>${coverage(s)}
   <div class="nutrition-review-layout">
    <div class="pfc-summary"><p class="pfc-summary-title">PFCのエネルギー比率</p><div class="pfc-visual"><div class="nutrition-ring"><svg viewBox="0 0 132 132" role="img" aria-label="入力した栄養素の熱量比。${macros.map((x, i) => x[0] + ' ' + Math.round(ratios[i] * 100) + '%').join('、')}"><circle cx="66" cy="66" r="52" fill="none" stroke="var(--line)" stroke-width="11"/>${arcs}</svg><div class="ring-center">${value(m.cal)}<small>kcal${measure() === 'average' ? '/日' : ''}</small><b>摂取${measure() === 'average' ? 'の1日平均' : 'の合計'}</b></div></div><ul class="pfc-legend">${macros.map(([label, k, letter, color], i) => `<li><span class="pfc-key" style="background:${color}" aria-hidden="true"></span><span>${letter} ${label}</span><strong>${energy ? Math.round(ratios[i] * 100) + '%' : '—'}</strong></li>`).join('')}</ul></div></div>
    <div class="all-nutrients"><h3>栄養素の一覧</h3><table class="nutrition-values"><caption class="sr-only">記録できる栄養項目の全一覧</caption><thead><tr><th>項目</th><th>${measure() === 'average' ? '1日平均' : '合計'}</th><th>記録日数</th></tr></thead><tbody>${fields.map(({ key, label, unit }) => `<tr><th scope="row">${label}</th><td><strong>${value(m[key])}</strong><small>${unit}${measure() === 'average' ? '/日' : ''}</small></td><td>${m[key].days ? m[key].days + '日' : '未入力'}</td></tr>`).join('')}</tbody></table></div>
   </div>${note()}<p class="form-note">PFCの比率は、期間内に入力されたたんぱく質・脂質・炭水化物を熱量に換算しています。</p>${state.reviewPeriod === 'day' && data.profile.targetCalories ? `<div class="nutrition-caption ${m.cal.total > data.profile.targetCalories ? 'over-target' : ''}"><span>1日の目標まで</span><strong>${m.cal.total == null ? '—' : m.cal.total <= data.profile.targetCalories ? 'あと ' + fmt(data.profile.targetCalories - m.cal.total) : '目標より ' + fmt(m.cal.total - data.profile.targetCalories)} kcal</strong></div>` : ''}</section>`;
  }
  return { range, stats, navigation, controls, calories, nutrition };
})();

