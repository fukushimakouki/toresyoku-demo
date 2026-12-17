/* Daily journal view. All values come from the signed-in account. */
window.JournalView = (() => {
  const labels = { meal: '食事', workout: '運動', weight: '体重' };
  const periods = {
    朝食: ['朝', 'sun'],
    昼食: ['昼', 'utensils'],
    間食: ['間食', 'leaf'],
    夕食: ['夜', 'bowl'],
    区分なし: ['その他', 'bowl'],
  };
  function modes() {
    return sectionSwitch(
      'record-kind',
      [
        ['meal', '食事'],
        ['workout', '運動'],
        ['weight', '体重'],
      ],
      state.recordKind,
      '記録の種類',
    );
  }
  function header(title, description = '') {
    return `<div class="concept-heading"><div><h1>${title}</h1>${description ? `<p>${description}</p>` : ''}</div>${dateNavigation()}</div>`;
  }
  function rows(kind, items) {
    return items.length
      ? items
          .map(
            (item) =>
              `<article class="demo-log-row"><div class="demo-row-copy"><h3>${esc(item.name)}</h3><p>${kind === 'meal' ? `${esc(item.mealType || '区分なし')}${item.quantity ? ' · ' + esc(item.quantity) : ''}` : `${item.minutes ? item.minutes + '分' : '運動の記録'}${item.sets ? ' · ' + item.sets + 'セット' : ''}${item.reps ? ' × ' + item.reps + '回' : ''}`}</p></div><strong>${item.calories == null ? '—' : fmt(item.calories)}<small>kcal</small></strong><button class="demo-edit" data-action="edit-record" data-kind="${kind}" data-id="${item.id}" aria-label="${esc(item.name)}を編集">${icon('edit')}</button></article>`,
          )
          .join('')
      : `<div class="demo-empty"><p>まだ記録がありません。</p><small>「${kind === 'meal' ? '食事' : '運動'}を記録」から追加できます。</small></div>`;
  }
  function weight() {
    const r = rec();
    return `<section class="demo-weight"><div class="weight-reading"><p>${state.date === TODAY ? '今日' : 'この日'}の体重</p><h2>${r.weight ? fmt(r.weight) : '—'}<small>kg</small></h2><p>目標 ${data.profile.targetWeight ? fmt(data.profile.targetWeight) + ' kg' : '未設定'}</p></div><div class="weight-actions"><button class="button concept-primary" data-action="weight">${icon('plus')}${r.weight ? '体重を変更' : '体重を記録'}</button></div></section>`;
  }
  function workout() {
    const steps = rec().steps;
    return `<section class="demo-workout"><div class="activity-intro"><div><p>からだを動かした記録</p><h2>${fmt(totals().burn)}<small>kcal 消費</small></h2></div><button class="button concept-primary" data-action="record" data-kind="workout">${icon('plus')}運動を記録</button></div><div class="demo-record-list">${rows('workout', rec().workouts)}</div><div class="energy-walking"><div><h3>一日の歩数</h3><p>歩行による消費カロリーを計算します。</p></div><strong>${steps == null ? '—' : fmt(steps)}<small>歩</small></strong><button class="text-button" data-action="steps">${icon('plus')}${steps == null ? '歩数を記録' : '変更する'}</button></div><button class="text-button activity-review" data-action="review-jump" data-value="calories">消費カロリーをふり返る ${icon('arrow')}</button></section>`;
  }
  function clockHint() {
    return state.date === TODAY
      ? `<div class="timeline-clock"><span title="日本時間：朝 5〜11時、昼 11〜15時、間食 15〜18時、夜 18〜翌5時">いまは${periods[JournalMetrics.mealPeriod()][0]}の時間帯</span>${state.timelineAuto ? '' : '<button class="text-button" data-action="timeline-now">今の時間帯へ ' + icon('arrow') + '</button>'}</div>`
      : '';
  }
  function timeline() {
    const r = rec(),
      kind = state.recordKind,
      keys = Object.keys(periods).filter(
        (k) => k !== '区分なし' || r.meals.some((m) => !m.mealType || !periods[m.mealType]),
      );
    if (!keys.includes(state.timelinePeriod)) state.timelinePeriod = JournalMetrics.mealPeriod();
    const period = state.timelinePeriod,
      items = r.meals.filter((m) => (periods[m.mealType] ? m.mealType : '区分なし') === period),
      total = items.reduce((n, m) => n + Number(m.calories || 0), 0);
    const main =
      kind === 'weight'
        ? weight()
        : kind === 'workout'
          ? workout()
          : `<div class="journey-layout">
   <nav class="day-path" aria-label="食事の時間帯">${keys
     .map((k, i) => {
       const name = periods[k][0],
         count = r.meals.filter(
           (m) => (periods[m.mealType] ? m.mealType : '区分なし') === k,
         ).length;
       const word =
         k === '間食'
           ? '<span class="buddy-snack-word"><span>間</span><span>食</span></span>'
           : name;
       return `<button class="period-step ${k === period ? 'selected' : ''}" data-action="timeline-period" data-value="${k}" aria-pressed="${k === period}" aria-label="${name} ${count}件の記録"><span class="period-index" aria-hidden="true">${String(i + 1).padStart(2, '0')}</span><span><strong>${word}</strong><small>${count}件の記録</small></span></button>`;
     })
     .join('')}</nav>
   <div class="journey-content">
    <section class="timeline-feature record-overview-text">
     <button class="buddy-monkey-bars" type="button" data-action="buddy-monkey-bars" aria-label="棒人間くんに雲梯を渡ってもらう" title="棒人間くんに雲梯を渡ってもらう"><buddy-ladder aria-hidden="true"></buddy-ladder></button>
     <button class="buddy-pullup-grip" type="button" data-action="buddy-pullup" aria-label="棒人間くんに懸垂してもらう" title="棒人間くんに懸垂してもらう"><span class="buddy-grip-bar" aria-hidden="true"></span></button>
     <div class="time-feature-copy"><p class="time-label">${period}${state.date === TODAY && state.timelineAuto ? '<span class="auto-time-tag">時間に合わせて表示</span>' : ''}</p><h2>${periods[period][0]}の記録</h2></div>
     <div class="record-energy-summary">
      <p class="feature-energy"><span class="feature-energy-label">摂取カロリー</span><strong>${fmt(total)}</strong><span>kcal</span></p>
      <p class="feature-energy daily-intake"><span class="feature-energy-label">一日の合計</span><strong>${fmt(totals(r).cal)}</strong><span>kcal</span></p>
     </div>
     <button class="button concept-primary" data-action="record" data-kind="meal">${icon('plus')}${period === '区分なし' ? '食事' : period}を記録</button>
    </section>
    ${items.length ? `<section class="timeline-entries" aria-label="${period}に食べたもの"><div class="entries-heading"><h3>食べたもの</h3><span>${items.length}件</span></div>${rows('meal', items)}</section>` : `<div class="record-empty"><p>まだ${period === '区分なし' ? 'この区分の食事' : period}の記録がありません。</p><small>食べたものや量、カロリーを入力して記録できます。</small></div>`}
   </div>
  </div>`;
    return `<div class="timeline-demo">${header('一日の流れ')}<div class="journal-toolbar">${modes()}${kind === 'meal' ? clockHint() : ''}</div><div id="record-kind-content" role="tabpanel" aria-labelledby="record-kind-${kind}">${main}</div></div>`;
  }
  return {
    renderHome() {
      return timeline();
    },
  };
})();

