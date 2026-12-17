/* トレ食 dashboard: shared views, authenticated APIs, and acknowledged saves. */
const $ = (s, root = document) => root.querySelector(s);
const $$ = (s, root = document) => [...root.querySelectorAll(s)];
const esc = (s) =>
  String(s ?? '').replace(
    /[&<>"']/g,
    (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c],
  );
const paths = {
  grid: '<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
  book: '<path d="M4 3h13a3 3 0 0 1 3 3v15H6a3 3 0 0 1-3-3V5a2 2 0 0 1 2-2Zm0 14h16M7 7h9M7 11h6"/>',
  chart: '<path d="M3 3v18h18M7 15l5-6 4 3 5-8"/>',
  bars: '<path d="M4 21V12m5 9V7m5 14V10m5 11V3"/>',
  sparkles:
    '<path d="m12 3 2.8 6.2L21 12l-6.2 2.8L12 21l-2.8-6.2L3 12l6.2-2.8L12 3ZM20 2v4m-2-2h4"/>',
  history: '<path d="M3 10a9 9 0 1 1 1 7M3 4v6h6m3-4v6l4 2"/>',
  settings:
    '<path d="m9 3-.7 2.3-2 .9L4 5.8 2 9.2l1.7 1.8v2L2 14.8l2 3.4 2.3-.4 2 .9L9 21h4l.7-2.3 2-.9 2.3.4 2-3.4-1.7-1.8v-2L20 9.2l-2-3.4-2.3.4-2-.9L13 3H9Z"/><circle cx="11" cy="12" r="3"/>',
  leaf: '<path d="M20 3C7 2 2 8 5 15s16 5 15-12ZM4 21 15 10M7 17l-1-5m5 1h6"/>',
  'chevron-right': '<path d="m9 5 7 7-7 7"/>',
  'chevron-left': '<path d="m15 5-7 7 7 7"/>',
  calendar:
    '<rect x="3" y="5" width="18" height="16" rx="3"/><path d="M7 3v4m10-4v4M3 11h18m-14 4h2m4 0h2m-8 3h2"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  x: '<path d="m6 6 12 12M6 18 18 6"/>',
  arrow: '<path d="M5 12h14m-5-5 5 5-5 5"/>',
  up: '<path d="M12 19V5m-6 6 6-6 6 6"/>',
  weight:
    '<rect x="4" y="4" width="16" height="17" rx="4"/><path d="M8 9a5 5 0 0 1 8 0m-4 2 2-4"/>',
  utensils: '<path d="M5 3v7m4-7v7M3 3v5a4 4 0 0 0 8 0V3M7 12v9M20 3c-5 2-5 10 0 10V3Zm0 10v8"/>',
  dumbbell: '<path d="m7 7 10 10M4 10l6-6m4 16 6-6M2 8l6-6m8 20 6-6M3 12l9-9m0 18 9-9"/>',
  flame: '<path d="M12 3c1 5 6 6 6 12a6 6 0 0 1-12 0c0-3 2-5 3-7 0 4 3 4 3 1V3Z"/>',
  check: '<path d="m5 12 4 4L19 6"/>',
  edit: '<path d="m15 4 5 5M4 20l5-1L21 7l-5-5L4 14v6Z"/>',
  bowl: '<path d="M3 11h18a9 9 0 0 1-18 0Zm3 9h12M8 4v3m4-4v4m4-3v3"/>',
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1 1m12 12 1 1M5 19l1-1M18 6l1-1"/>',
  play: '<rect x="2" y="5" width="20" height="14" rx="4"/><path d="m10 9 5 3-5 3V9Z"/>',
  info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v6m0-10v1"/>',
  logout: '<path d="M9 4H4v16h5m3-8h9m-4-4 4 4-4 4"/>',
  user: '<circle cx="12" cy="8" r="4"/><path d="M4 21v-2a8 8 0 0 1 16 0v2"/>',
  heart: '<path d="M20 5c-3-3-6-1-8 1-2-2-5-4-8-1-5 5 3 11 8 15 5-4 13-10 8-15Z"/>',
};
function icon(name) {
  return `<i data-icon="${name}"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths[name] || paths.leaf}</svg></i>`;
}
function hydrate() {
  $$('i[data-icon]')
    .filter((el) => !el.firstElementChild)
    .forEach((el) => (el.innerHTML = icon(el.dataset.icon).replace(/^<i[^>]*>|<\/i>$/g, '')));
}
const fmt = (n) => Number(n || 0).toLocaleString('ja-JP', { maximumFractionDigits: 1 });
const iso = (d) =>
  `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
let TODAY = JournalMetrics.clock().date;
const dayDate = (s) => new Date(s + 'T12:00:00');
const shift = (s, n) => {
  let d = dayDate(s);
  d.setDate(d.getDate() + n);
  return iso(d);
};
const dateText = (s) =>
  dayDate(s).toLocaleDateString('ja-JP', { month: 'long', day: 'numeric', weekday: 'short' });
const ym = (s) => dayDate(s).toLocaleDateString('ja-JP', { year: 'numeric', month: 'long' });
const config = window.dashboardConfig;
const remote = JournalApi.create(config, window.dashboardApi);
const themeKey = 'toresyoku-theme-v1:' + config.accountId;
let theme = '#c92228';
try {
  const saved = localStorage.getItem(themeKey);
  if (/^#[0-9a-f]{6}$/i.test(saved || '')) theme = saved;
} catch {}
let data = {
  profile: JournalApi.profileToUi(config.profile),
  records: {},
  chats: { meal: [], workout: [] },
  theme,
  achievement: {
    recordedProposals: 0,
    doneCount: 0,
    totalCount: 0,
    percent: 0,
    dailyResults: [],
    recentResults: [],
  },
  recommendation: {
    meals: [],
    workouts: [],
    mealExchangeId: null,
    workoutExchangeId: null,
    mealCheck: null,
    workoutCheck: null,
  },
};
let ready = false,
  loadError = '',
  mutationBusy = false;
const chatStatus = {
  meal: { busy: false, error: '', loaded: false, draft: '' },
  workout: { busy: false, error: '', loaded: false, draft: '' },
};
let state = {
  page: 'home',
  date: TODAY,
  logTab: 'meal',
  recordKind: 'meal',
  concept: 'timeline',
  timelinePeriod: JournalMetrics.mealPeriod(),
  timelineAuto: true,
  reviewTab: 'calories',
  reviewPeriod: 'day',
  reviewMeasure: 'total',
  reviewDetailsOpen: false,
  range: 7,
  chart: 'line',
  aiTab: 'meal',
  calendarMonth: TODAY.slice(0, 7),
};
function syncTheme() {
  document.documentElement.style.setProperty('--green', data.theme);
  const matrix = $('#brand-theme-matrix');
  if (!matrix) return;
  const rgb = [1, 3, 5].map((start) => parseInt(data.theme.slice(start, start + 2), 16));
  // Shift the logo's red tones to the theme color; neutral pixels stay unchanged.
  const [r, g, b] = [(rgb[0] - 201) / 167, (rgb[1] - 34) / 167, (rgb[2] - 40) / 167];
  matrix.setAttribute(
    'values',
    [1 + r, -r, 0, 0, 0, g, 1 - g, 0, 0, 0, b, -b, 1, 0, 0, 0, 0, 0, 1, 0]
      .map((value) => Number(value.toFixed(6)))
      .join(' '),
  );
}
function saveTheme() {
  try {
    localStorage.setItem(themeKey, data.theme);
  } catch {
    toast('テーマカラーを保存できませんでした。');
  }
}
function applySavedRecords(next, dates) {
  const before = data.records;
  data.records = next;
  window.GymBuddy?.report(before, next, dates);
}
async function saveDay(date, draft) {
  const saved = await remote.saveDay(date, draft);
  applySavedRecords({ ...data.records, [date]: saved }, [date]);
  return saved;
}
async function withMutation(form, action) {
  if (mutationBusy) return;
  mutationBusy = true;
  const buttons = $$('button,input[type=submit]', form),
    disabled = buttons.map((button) => button.disabled);
  buttons.forEach((button) => (button.disabled = true));
  const old = $(':scope > .save-error', form);
  if (old) old.remove();
  try {
    await action();
  } catch (error) {
    if (form.isConnected) {
      const note = document.createElement('p');
      note.className = 'save-error';
      note.setAttribute('role', 'alert');
      note.textContent = error.message;
      form.append(note);
    }
    toast(error.message);
  } finally {
    mutationBusy = false;
    buttons.forEach((button, i) => (button.disabled = disabled[i]));
  }
}
function closeSavedForm(form) {
  if (form.isConnected) closeModal();
  render();
}
function updateMenu(topic, reply) {
  const menu = JournalApi.menuFromReply(topic, reply);
  if (menu.length) {
    const meal = topic === 'meal';
    data.recommendation[meal ? 'meals' : 'workouts'] = menu;
    data.recommendation[meal ? 'mealExchangeId' : 'workoutExchangeId'] =
      reply.exchangeId ?? reply.id ?? null;
    data.recommendation[meal ? 'mealCheck' : 'workoutCheck'] = reply.checkState || null;
  }
}
async function loadAchievement() {
  if (!config.chatChecksUrl) return;
  try {
    data.achievement = await remote.achievementSummary();
  } catch {
    // 達成率の取得に失敗しても他機能の表示は止めない
  }
}
async function loadChat(topic) {
  try {
    const rows = await remote.history(topic);
    data.chats[topic] = JournalApi.chatToUi(topic, rows);
    for (const row of rows) updateMenu(topic, row);
    chatStatus[topic].loaded = true;
    chatStatus[topic].error = '';
  } catch (error) {
    chatStatus[topic].error = error.message;
  }
}
async function bootstrap() {
  ready = false;
  loadError = '';
  render();
  const hasEmbeddedProfile = config.profile && Object.keys(config.profile).length > 0;
  const chatLoads = Promise.all([loadChat('meal'), loadChat('workout'), loadAchievement()]);
  try {
    const [records, profile] = await Promise.all([
      remote.records(),
      hasEmbeddedProfile ? Promise.resolve(data.profile) : remote.profile(),
    ]);
    data.records = records;
    data.profile = profile;
    ready = true;
    render();
    await chatLoads;
    render();
  } catch (error) {
    loadError = error.message;
    render();
  }
}
function toast(message) {
  $('#toast').textContent = message;
  $('#toast').classList.add('show');
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => $('#toast').classList.remove('show'), 3000);
}
function rec(date = state.date) {
  return data.records[date] || { weight: null, steps: null, meals: [], workouts: [] };
}
function totals(r = rec()) {
  let sum = (k) => r.meals.reduce((a, b) => a + Number(b[k] || 0), 0);
  return {
    cal: sum('calories'),
    burn: r.workouts.reduce((a, b) => a + Number(b.calories || 0), 0),
    p: sum('proteinG'),
    f: sum('fatG'),
    c: sum('carbohydratesG'),
    fiber: sum('fiberG'),
    salt: sum('saltG'),
  };
}
function latestWeight() {
  return (
    Object.entries(data.records)
      .filter(([k, v]) => k <= state.date && v.weight)
      .sort((a, b) => b[0].localeCompare(a[0]))[0]?.[1].weight ?? null
  );
}

function weightChart(large = false) {
  let dates = Array.from({ length: state.range }, (_, i) => shift(state.date, i - state.range + 1));
  let vals = dates.map((s) => rec(s).weight);
  let actual = vals.filter((v) => Number.isFinite(v) && v > 0),
    target = Number(data.profile.targetWeight) || 0;
  const plotted = target > 0 ? [...actual, target] : actual;
  let min = plotted.length ? Math.floor(Math.min(...plotted) - 0.6) : 0,
    max = plotted.length ? Math.ceil(Math.max(...plotted) + 0.6) : 1;
  const w = 560,
    h = 180,
    left = 28,
    right = 18,
    top = 12,
    bottom = 25;
  const W = w - left - right,
    H = h - top - bottom;
  let x = (i) => left + (i * W) / Math.max(dates.length - 1, 1),
    y = (v) => top + ((max - v) / (max - min)) * H;
  let pts = vals.map((v, i) => (v ? [x(i), y(v), v, i] : null)).filter(Boolean);
  let lines = pts.map((p) => `${p[0]},${p[1]}`).join(' ');
  let grid = Array.from({ length: 4 }, (_, i) => {
    let v = max - ((max - min) * i) / 3;
    return `<line class="chart-grid" x1="${left}" y1="${y(v)}" x2="${w - right}" y2="${y(v)}"/><text x="0" y="${y(v) + 3}">${fmt(v)}</text>`;
  }).join('');
  let path = pts.length ? `M ${pts.map((p) => p.slice(0, 2).join(',')).join(' L ')}` : '';
  let area = pts.length
    ? `${path} L ${pts.at(-1)[0]},${h - bottom} L ${pts[0][0]},${h - bottom} Z`
    : '';
  let labels = dates
    .map((s, i) =>
      i % Math.max(1, Math.floor(dates.length / 6)) === 0 || i === dates.length - 1
        ? `<text text-anchor="middle" x="${x(i)}" y="${h - 4}">${dayDate(s).getMonth() + 1}/${dayDate(s).getDate()}</text>`
        : '',
    )
    .join('');
  return `<svg class="chart ${large ? 'progress-page-chart' : ''}" viewBox="0 0 ${w} ${h}" preserveAspectRatio="none" role="img" aria-label="${state.range}日間の体重推移。${pts.length ? `最新の体重 ${pts.at(-1)[2]}キログラム` : '記録なし'}。${target ? `目標${target}キログラム` : '目標未設定'}"><defs><linearGradient id="chartFill" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="var(--green)" stop-opacity=".13"/><stop offset="1" stop-color="var(--green)" stop-opacity=".005"/></linearGradient></defs>${grid}${target ? `<line x1="${left}" y1="${y(target)}" x2="${w - right}" y2="${y(target)}" stroke="#aab4bc" stroke-dasharray="5 5"/><text x="${w - right}" y="${y(target) - 6}" text-anchor="end">目標 ${target} kg</text>` : ''}${state.chart === 'line' ? `<path d="${area}" fill="url(#chartFill)"/><path d="${path}" fill="none" stroke="var(--green)" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>${pts.map((p) => `<circle cx="${p[0]}" cy="${p[1]}" r="${p === pts.at(-1) ? 4 : 2.5}" fill="white" stroke="var(--green)" stroke-width="2"><title>${dateText(dates[p[3]])}：${p[2]} kg</title></circle>`).join('')}` : pts.map((p) => `<rect x="${p[0] - Math.min(12, (W / dates.length) * 0.3)}" y="${p[1]}" width="${Math.min(24, (W / dates.length) * 0.6)}" height="${h - bottom - p[1]}" rx="3" fill="var(--green)" opacity=".6"><title>${dateText(dates[p[3]])}：${p[2]} kg</title></rect>`).join('')}${labels}${!pts.length ? '<text x="280" y="85" text-anchor="middle">この期間の体重記録はありません</text>' : ''}</svg>`;
}
function chartPanel(large = false) {
  let w = rec().weight || latestWeight();
  let prev = rec(shift(state.date, -state.range + 1)).weight;
  let diff = prev ? Math.round((w - prev) * 10) / 10 : 0;
  return `<section class="panel"><div class="panel-heading"><h2>${icon('chart')}体重の推移</h2><div class="chart-toolbar"><div class="segmented">${[7, 30].map((n) => `<button data-action="range" data-value="${n}" class="${state.range === n ? 'selected' : ''}" aria-pressed="${state.range === n}">${n === 7 ? '1週間' : '1か月'}</button>`).join('')}</div><button class="chart-type-button ${state.chart === 'line' ? 'selected' : ''}" data-action="chart-type" data-value="line" aria-label="折れ線グラフ" aria-pressed="${state.chart === 'line'}">${icon('chart')}</button><button class="chart-type-button ${state.chart === 'bar' ? 'selected' : ''}" data-action="chart-type" data-value="bar" aria-label="棒グラフ" aria-pressed="${state.chart === 'bar'}">${icon('bars')}</button></div></div><div class="chart-meta"><div class="chart-big">${w == null ? '—' : fmt(w)}<small>kg</small></div>${prev && w != null ? `<span class="chart-change">${diff > 0 ? '+' : ''}${fmt(diff)} kg <span>／ 期間内の変化</span></span>` : ''}</div><div class="chart-legend"><span class="legend">体重</span><span class="legend target">目標体重</span><span style="margin-left:auto">単位：kg</span></div>${weightChart(large)}</section>`;
}

function videoLink(name, kind) {
  return `<button class="text-button" data-action="videos" data-name="${esc(name)}" data-kind="${kind}">${icon('play')}参考動画</button>`;
}
function field(label, name, value, type = 'text', attrs = '', suffix = '') {
  return `<label class="field"><span>${label}</span>${suffix ? '<div class="input-suffix">' : ''}<input type="${type}" name="${name}" value="${esc(value)}" ${attrs}>${suffix ? `<span>${suffix}</span></div>` : ''}</label>`;
}

function selectField(label, name, value, options) {
  return `<label class="field"><span>${label}</span><select name="${name}" ${['gender', 'environment'].includes(name) ? 'required' : ''}>${options.map((o) => `<option value="${o === '未設定' ? '' : esc(o)}" ${value === o ? 'selected' : ''}>${esc(o)}</option>`).join('')}</select></label>`;
}

function modal(title, content, eyebrow = 'DAILY RECORD') {
  if ($('#modal').open) $('#modal').close();
  $('#modal-title').textContent = title;
  $('#modal-eyebrow').textContent = eyebrow;
  $('#modal-content').innerHTML = content;
  hydrate();
  $('#modal').showModal();
}

function closeModal() {
  $('#modal').close();
}

function openWeight(date = state.date) {
  if (date > TODAY) {
    toast('未来の日付には記録できません。');
    return;
  }
  modal(
    '体重を記録',
    `<form id="weight-form" data-original-date="${date}"><div class="form-grid">${field('記録する日', 'date', date, 'date', `max="${TODAY}" required`)}${field('体重', 'weight', rec(date).weight ?? '', 'number', 'step="0.1" min="30" max="200" required placeholder="68.4"', 'kg')}</div><p class="form-note">同じ日に入力し直すと、その日の体重が更新されます。</p><div class="form-actions">${rec(date).weight ? `<button type="button" class="danger" data-action="delete-weight" data-date="${date}">この体重記録を削除</button>` : ''}<button class="button primary">${icon('check')}体重を保存</button></div></form>`,
    'BODY & PROGRESS',
  );
}

function openCalendar() {
  let [year, month] = state.calendarMonth.split('-').map(Number),
    first = new Date(year, month - 1, 1),
    length = new Date(year, month, 0).getDate(),
    start = (first.getDay() + 6) % 7;
  modal(
    'カレンダー',
    `<div class="month-heading"><button data-action="month-prev" aria-label="前の月">${icon('chevron-left')}</button><strong>${year}年 ${month}月</strong><button data-action="month-next" aria-label="次の月">${icon('chevron-right')}</button></div><div class="calendar-grid">${['月', '火', '水', '木', '金', '土', '日'].map((s) => `<span class="cal-label">${s}</span>`).join('')}${'<span></span>'.repeat(start)}${Array.from(
      { length },
      (_, i) => {
        let date = `${year}-${String(month).padStart(2, '0')}-${String(i + 1).padStart(2, '0')}`;
        return `<button class="${date === state.date ? 'selected' : ''} ${rec(date).steps != null || rec(date).weight || rec(date).meals.length || rec(date).workouts.length ? 'recorded' : ''}" data-action="calendar-date" data-date="${date}" aria-label="${dateText(date)}" aria-pressed="${date === state.date}" ${date > TODAY ? 'disabled' : ''}>${i + 1}</button>`;
      },
    ).join(
      '',
    )}</div><p class="calendar-hint">● 記録がある日</p><div class="calendar-footer"><button class="text-button" data-action="calendar-today">今日に戻る</button></div>`,
    'YOUR WELLNESS CALENDAR',
  );
}

function monthCalendar() {
  const [year, month] = state.calendarMonth.split('-').map(Number),
    start = (new Date(year, month - 1, 1).getDay() + 6) % 7,
    length = new Date(year, month, 0).getDate();
  return `<section class="panel dashboard-calendar"><div class="panel-heading"><div><h2>記録カレンダー</h2></div><button class="text-button" data-action="today">今日に戻る ${icon('arrow')}</button></div><div class="month-heading"><button class="icon-button" data-action="month-prev" aria-label="前の月">${icon('chevron-left')}</button><strong>${year}年 ${month}月</strong><button class="icon-button" data-action="month-next" aria-label="次の月">${icon('chevron-right')}</button></div><div class="calendar-grid">${['月', '火', '水', '木', '金', '土', '日'].map((s) => `<span class="cal-label">${s}</span>`).join('')}${'<span></span>'.repeat(start)}${Array.from(
    { length },
    (_, i) => {
      let date = `${year}-${String(month).padStart(2, '0')}-${String(i + 1).padStart(2, '0')}`,
        r = rec(date),
        recorded = r.steps != null || r.weight || r.meals.length || r.workouts.length;
      return `<button class="${date === state.date ? 'selected' : ''} ${date === TODAY ? 'is-today' : ''} ${recorded ? 'recorded' : ''}" data-action="calendar-date" data-date="${date}" aria-label="${dateText(date)}" aria-pressed="${date === state.date}" ${date > TODAY ? 'disabled' : ''}>${i + 1}</button>`;
    },
  ).join(
    '',
  )}</div><div class="calendar-key"><span><b class="key-selected"></b>選択中</span><span><b class="key-recorded"></b>記録あり</span><span><b class="key-today"></b>今日</span></div></section>`;
}
function calorieBalancePanel() {
  const t = totals(),
    goal = Number(data.profile.targetCalories),
    parts = JournalMetrics.calorieSegments(t.cal, goal),
    hasGoal = parts.hasGoal,
    over = parts.excessCalories > 0,
    circumference = 2 * Math.PI * 52;
  const energy = JournalEnergy.estimate(data.profile, data.records, state.date),
    kcal = (n) => (n == null ? '—' : fmt(Math.round(n)));
  const intakeKnown = rec().meals.some((item) => item.calories != null);
  const balance =
    energy.balanceCalories == null
      ? '—'
      : `${energy.balanceCalories > 0 ? '+' : ''}${kcal(energy.balanceCalories)}`;
  const incomplete = !energy.available
    ? energy.reason
    : !energy.intakeComplete
      ? '食事のカロリーが未入力、または一部未入力です。記録がそろうと差し引きを表示します。'
      : !energy.workoutComplete
        ? 'カロリー未入力の運動があります。推定消費は入力済みの運動だけを含む暫定値です。'
        : '';
  const remaining = goal - t.cal,
    status = !hasGoal
      ? '摂取目標は未設定'
      : over
        ? '目標を超過'
        : remaining === 0
          ? '目標に到達'
          : '目標まで';
  const withinArc = parts.withinRatio * circumference,
    excessArc = parts.excessRatio * circumference;
  return `<section class="panel ${over ? 'calorie-over-target' : ''}"><div class="panel-heading"><h2>摂取と消費のバランス</h2><span class="muted" style="font-size:10px">${dateText(state.date)}</span></div>
  <div class="calorie-ring-layout"><div class="nutrition-ring calorie-ring ${over ? 'over-target' : ''}"><svg viewBox="0 0 132 132" role="img" aria-label="${hasGoal ? `摂取 ${fmt(t.cal)} kcal、目標 ${fmt(goal)} kcal。目標内 ${fmt(parts.withinCalories)} kcal${over ? '、超過 ' + fmt(parts.excessCalories) + ' kcal' : '、目標まで ' + fmt(remaining) + ' kcal'}` : '摂取目標は未設定'}">
   <circle cx="66" cy="66" r="52" fill="none" stroke="var(--line)" stroke-width="12"/>
   <circle class="calorie-progress" cx="66" cy="66" r="52" fill="none" stroke="var(--green)" stroke-width="12" stroke-dasharray="${withinArc} ${circumference - withinArc}" stroke-linecap="${over ? 'butt' : 'round'}"/>
   ${over ? `<circle class="calorie-excess" cx="66" cy="66" r="52" fill="none" stroke="#8f1119" stroke-width="12" stroke-dasharray="${excessArc} ${circumference - excessArc}" stroke-dashoffset="${-withinArc}" stroke-linecap="butt"/>` : ''}
  </svg><div class="ring-center"><small>${status}</small>${hasGoal ? (over ? '+' : '') + fmt(Math.abs(remaining)) : '—'}<b>kcal</b></div></div><div class="balance-legend"><div><span class="legend orange">摂取カロリー</span><strong>${intakeKnown ? fmt(t.cal) : '—'}<small> kcal</small></strong></div><div><span class="legend purple">一日の推定消費</span><strong id="energy-total-calories">${kcal(energy.totalCalories)}<small> kcal</small></strong></div></div></div>
  ${over ? `<div class="calorie-segment-key"><span><b class="within-key" aria-hidden="true"></b>目標内 ${fmt(parts.withinCalories)} kcal</span><span><b class="excess-key" aria-hidden="true"></b>超過 ${fmt(parts.excessCalories)} kcal</span></div>` : ''}
  ${hasGoal ? `<div class="calorie-goal-summary ${over ? 'over-target' : ''}"><span>目標 ${fmt(goal)} kcal ／ 摂取 ${fmt(t.cal)} kcal</span><strong>${over ? '超過 · ' : ''}${fmt(Math.round((t.cal / goal) * 100))}%</strong></div>` : ''}
  <div class="energy-breakdown" aria-label="推定消費カロリーの内訳">
   <div><span>日常消費<small>安静時の代謝 × 普段の活動</small></span><strong>${kcal(energy.dailyCalories)}<small> kcal</small></strong></div>
   <div><span>歩行<small>${energy.steps == null ? '歩数未入力' : fmt(energy.steps) + '歩'}</small></span><strong>${kcal(energy.walkingCalories)}<small> kcal</small></strong></div>
   <div><span>記録した運動<small>${energy.workoutComplete ? '入力済みの運動を合計' : 'カロリー未入力の運動あり'}</small></span><strong>${kcal(energy.workoutCalories)}<small> kcal</small></strong></div>
  </div>
  <div class="daily-balance"><span>摂取と推定消費の差<small>記録した摂取 − 一日の推定消費</small></span><strong id="daily-calorie-balance">${balance} <small>kcal</small></strong></div>
  ${incomplete ? `<p class="energy-notice" role="status">${esc(incomplete)}</p>` : ''}
  <div class="energy-actions"><button class="text-button" data-action="steps">${icon('edit')}歩数を${energy.steps == null ? '記録' : '変更'}</button><button class="text-button" data-action="weight">${icon('weight')}体重を記録</button><button class="text-button" data-action="profile">${icon('settings')}計算の設定</button></div>
  <details class="energy-method"><summary>計算に使う情報と目安について</summary><p>身長・年齢・性別・普段の過ごし方と、選択日以前の最新の体重を使って概算します。${energy.weightDate ? `使用した体重：${fmt(energy.weightKg)} kg（${dateText(energy.weightDate)}）。` : ''}</p><p>歩数未入力のときは歩行分を加算しません。歩数に含めたウォーキングは、運動にも重ねて記録しないでください。食事の記録途中は、一日の収支とは異なります。</p><p>${over ? '円の濃い部分は、摂取量のうち目標を超えた分です。' : '円グラフは摂取目標への進捗です。'}推定消費は実測値ではなく目安です。</p></details></section>`;
}
function openSteps(date = state.date) {
  if (date > TODAY) {
    toast('未来の日付には記録できません。');
    return;
  }
  modal(
    '歩数を記録',
    `<form id="steps-form" data-date="${date}"><p class="section-description">${dateText(date)}の歩行</p><div class="form-grid">${field('一日の歩数', 'steps', rec(date).steps ?? '', 'number', 'min="0" max="100000" step="1" inputmode="numeric" placeholder="未入力"', '歩')}</div><p class="form-note">空欄は未記録、0は0歩として保存します。歩数に含めたウォーキングは運動にも重ねて記録しないでください。</p><div class="form-actions"><button type="button" class="button secondary" data-action="close">キャンセル</button><button class="button primary">${icon('check')}歩数を保存</button></div></form>`,
    'DAILY ACTIVITY',
  );
}
function weightSummary() {
  const entries = Object.entries(data.records)
    .filter(([d, r]) => d <= state.date && r.weight)
    .sort((a, b) => b[0].localeCompare(a[0]));
  const values = entries.map((x) => x[1].weight),
    current = values[0],
    prev = values[1],
    start = values.at(-1),
    avg = (rows) =>
      rows.length ? fmt(rows.reduce((a, b) => a + b[1].weight, 0) / rows.length) : '—';
  return `<section class="panel"><div class="panel-heading"><h2>体重のまとめ</h2><button class="text-button" data-action="weight">${icon('plus')}記録</button></div><div class="summary-tiles"><div><span>現在の体重</span><strong>${current ? fmt(current) : '—'}<small> kg</small></strong></div><div><span>前回からの変化</span><strong>${prev ? fmt(Math.round((current - prev) * 10) / 10) : '—'}<small> kg</small></strong></div><div><span>直近7日間の平均</span><strong>${avg(entries.filter(([d]) => d >= shift(state.date, -6)))}<small> kg</small></strong></div><div><span>選択月の平均</span><strong>${avg(entries.filter(([d]) => d.startsWith(state.date.slice(0, 7))))}<small> kg</small></strong></div></div><div class="daily-balance"><span>記録開始からの変化</span><strong>${start ? fmt(Math.round((current - start) * 10) / 10) : '—'}<small> kg</small></strong></div><h3 class="subheading">体重履歴</h3><div class="table-scroll dashboard-table"><table><thead><tr><th>日付</th><th>体重</th><th>前回比</th></tr></thead><tbody>${entries.map(([d, r], i) => `<tr><td><button class="table-action" data-action="select-date" data-date="${d}">${dateText(d)}</button></td><td>${fmt(r.weight)} kg</td><td>${entries[i + 1] ? fmt(Math.round((r.weight - entries[i + 1][1].weight) * 10) / 10) + ' kg' : '—'}</td></tr>`).join('')}</tbody></table></div></section>`;
}
const PROFILE_GOALS = ['体を絞りたい', '筋肉をつけたい', '体重を増やしたい', '健康を維持したい'];
function openProfile() {
  const p = data.profile;
  modal(
    'プロフィール',
    `<form id="profile-form"><p class="section-description">基本情報と体づくりの目標を変更できます。</p>
  <h3 class="profile-section-title">基本情報</h3><div class="profile-form-grid">
   ${field('表示名', 'name', p.name || '', 'text', 'required maxlength="50" autocomplete="nickname"')}
   ${field('年齢', 'age', p.age ?? '', 'number', 'min="15" max="90" step="1" required', '歳')}
   ${selectField('性別', 'gender', p.gender || '未設定', ['未設定', '男性', '女性', '回答しない'])}
   ${field('身長', 'height', p.height ?? '', 'number', 'min="100" max="250" step="1" required', 'cm')}
   <div class="profile-wide">${selectField('普段の過ごし方', 'activityLevel', p.activityLevel || '未設定', ['未設定', ...JournalEnergy.activities])}<p class="form-note">日常の消費カロリーの計算に使います。歩数と運動は別に加算します。</p></div>
   <div class="profile-wide">${selectField('運動環境', 'environment', p.environment || '未設定', ['未設定', '自宅（自重トレのみ）', '自宅（ダンベルあり）', 'ジムに通える', '外を走れる'])}</div>
   <div class="profile-wide">${field('アレルギー・苦手な食べ物', 'allergy', p.allergy || '', 'text', 'maxlength="200" placeholder="例：卵アレルギー、牛乳が苦手"')}</div>
  </div>
  <fieldset class="profile-goals"><legend>体づくりの目標（任意）</legend><div class="profile-goal-options">${[...PROFILE_GOALS, ''].map((goal) => `<label class="profile-goal-choice"><input type="radio" name="goal" value="${goal}" ${p.goal === goal ? 'checked' : ''}><span>${goal || '指定しない'}</span></label>`).join('')}</div></fieldset>
  <h3 class="profile-section-title">目標の数値</h3><div class="profile-form-grid">
   ${field('目標体重', 'targetWeight', p.targetWeight ?? '', 'number', 'min="30" max="200" step="0.1" placeholder="未設定"', 'kg')}
   ${field('目標日', 'targetDate', p.targetDate || '', 'date')}
   <div class="profile-wide">${field('1日の目標カロリー', 'targetCalories', p.targetCalories ?? '', 'number', 'min="500" max="10000" placeholder="未設定"', 'kcal')}</div>
  </div><div class="form-actions"><button class="button primary">${icon('check')}変更を保存</button></div><p class="form-note">変更はこのブラウザ内に保存され、模擬AIへの相談にも反映されます。</p>
 </form>
 <details class="profile-appearance form-disclosure"><summary>テーマカラー ${icon('chevron-right')}</summary><div class="theme-options">${['#c92228', '#c36526', '#327c9b', '#8b6598'].map((c, i) => `<button class="theme-swatch ${data.theme === c ? 'active' : ''}" data-action="theme" data-value="${c}" style="background:${c}" aria-label="${['レッド', 'オレンジ', 'ブルー', 'パープル'][i]}に変更"></button>`).join('')}<input id="custom-color" type="color" value="${data.theme}" aria-label="好きなテーマカラーを選ぶ"></div><button class="text-button" data-action="reset-theme" style="margin-top:12px">標準の色に戻す</button><p class="form-note">テーマカラーは選ぶとすぐに反映されます。</p></details>
 ${window.GymBuddy?.settings() || ''}
 <div class="profile-divider"></div><button class="text-button danger" data-action="logout">${icon('logout')}デモデータを初期化</button>`,
    'プロフィール',
  );
}
function chooseRecord() {
  modal(
    '何を記録しますか？',
    `<p class="section-description">${dateText(state.date)}の記録を追加します。</p><div class="record-choices"><button data-action="record" data-kind="meal"><strong>食事</strong><small>食べたもの・カロリー・栄養素</small>${icon('chevron-right')}</button><button data-action="record" data-kind="workout"><strong>運動</strong><small>運動の内容・消費カロリー</small>${icon('chevron-right')}</button><button data-action="weight"><strong>体重</strong><small>今日の体重を残す</small>${icon('chevron-right')}</button></div>`,
  );
}
function applyTheme(value) {
  data.theme = value;
  saveTheme();
  syncTheme();
  $$('.theme-swatch').forEach((b) => b.classList.toggle('active', b.dataset.value === value));
  let input = $('#custom-color');
  if (input) input.value = value;
  toast('テーマカラーを変更しました');
}
async function sendChat(message, recommend = false) {
  const topic = state.aiTab,
    status = chatStatus[topic];
  if (status.busy || !message.trim()) return;
  const outgoing = { role: 'user', text: message };
  data.chats[topic].push(outgoing);
  status.busy = true;
  status.error = '';
  status.draft = '';
  render();
  try {
    const reply = await remote.chat(topic, message, recommend);
    data.chats[topic].push({
      role: 'ai',
      exchangeId: reply.exchangeId ?? null,
      text: reply.reply,
      sample: reply.sample,
      menu: JournalApi.menuFromReply(topic, reply),
      checkState: null,
    });
    updateMenu(topic, reply);
    if (JournalApi.menuFromReply(topic, reply).length) {
      await loadAchievement();
    }
    if (reply.recorded?.length) {
      try {
        const next = await remote.records();
        applySavedRecords(next, Object.keys(next));
        toast('AIとの相談内容を記録しました');
      } catch (error) {
        toast('記録は保存されました。表示の更新に失敗したため再読み込みしてください。');
      }
    }
  } catch (error) {
    const index = data.chats[topic].indexOf(outgoing);
    if (index >= 0) data.chats[topic].splice(index, 1);
    status.draft = message;
    status.error = error.message;
  } finally {
    status.busy = false;
    render();
    if (state.aiTab === topic) $('#chat-form textarea')?.focus();
  }
}
// A closed native dialog keeps its form connected to the document.
function activeRecordForm(form) {
  return form.isConnected && $('#modal').open && $('#record-form') === form;
}
function syncRecordControls(form) {
  const rows = $$('.record-item', form),
    busy =
      mutationBusy ||
      form.dataset.estimatingAll === 'true' ||
      rows.some((row) => row.dataset.estimating === 'true');
  rows.forEach((row, index) => {
    $('.record-item-number', row).textContent = String(index + 1);
    $('[data-action="remove-record-item"]', row).hidden = !!row.dataset.id || rows.length === 1;
    $('[data-action="estimate"]', row).disabled = mutationBusy || row.dataset.estimating === 'true';
  });
  $('[type="submit"]', form).disabled = busy;
  $('[data-action="estimate-records"]', form).disabled = busy;
}
async function estimateCalories(row) {
  const form = row.closest('form'),
    name = $('[name="name"]', row),
    calories = $('[name="calories"]', row),
    note = $('.estimate-note', row),
    description = name.value.trim();
  if (!activeRecordForm(form) || mutationBusy || row.dataset.estimating === 'true') return;
  if (!description) {
    note.textContent = '先にこの項目の内容を入力してください。';
    name.focus();
    return;
  }
  const revision = row.dataset.revision || '0';
  row.dataset.estimating = 'true';
  syncRecordControls(form);
  note.classList.remove('save-error');
  note.textContent = 'デモ値を確認しています…';
  try {
    const value = await remote.estimate(form.dataset.kind, description, latestWeight());
    if (!activeRecordForm(form) || !row.isConnected) return;
    if (name.value.trim() !== description || (row.dataset.revision || '0') !== revision) {
      note.textContent =
        '入力が変わったため推定値を反映しませんでした。もう一度AIで調べてください。';
      return;
    }
    if (!Number.isInteger(value.calories) || value.calories < 0 || value.calories > 100000)
      throw new Error('カロリーを推定できませんでした。もう一度お試しください。');
    calories.value = String(value.calories);
    note.textContent = `デモ値 ${fmt(value.calories)} kcalを入力しました。実測・栄養推定ではありません。`;
  } catch (error) {
    if (activeRecordForm(form) && row.isConnected) {
      note.textContent = error.message;
      note.classList.add('save-error');
    }
  } finally {
    delete row.dataset.estimating;
    if (activeRecordForm(form)) syncRecordControls(form);
  }
}
async function estimateRecordItems(form) {
  if (
    !activeRecordForm(form) ||
    mutationBusy ||
    form.dataset.estimatingAll === 'true' ||
    $$('.record-item[data-estimating="true"]', form).length
  )
    return;
  form.dataset.estimatingAll = 'true';
  syncRecordControls(form);
  try {
    for (const row of $$('.record-item', form)) {
      if (!activeRecordForm(form)) break;
      if (row.isConnected) await estimateCalories(row);
    }
  } finally {
    delete form.dataset.estimatingAll;
    if (activeRecordForm(form)) syncRecordControls(form);
  }
}
function sectionSwitch(action, choices, selected, label) {
  return `<div class="focus-switch" role="tablist" aria-label="${label}">${choices.map(([value, text, ic]) => `<button id="${action}-${value}" type="button" role="tab" aria-selected="${value === selected}" aria-controls="${action}-content" tabindex="${value === selected ? 0 : -1}" data-action="${action}" data-value="${value}" class="${value === selected ? 'selected' : ''}">${ic ? icon(ic) : ''}${text}</button>`).join('')}</div>`;
}
function dateNavigation() {
  return `<div class="day-navigation"><div class="day-controls"><button class="icon-button" data-action="day-prev" aria-label="前の日">${icon('chevron-left')}</button><button class="day-picker" data-action="calendar" aria-label="${dayDate(state.date).toLocaleDateString('ja-JP', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'short' })}。カレンダーを開く">${icon('calendar')}<span>${dayDate(state.date).toLocaleDateString('ja-JP', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'short' })}</span>${state.date === TODAY ? '<small>今日</small>' : ''}</button><button class="icon-button" data-action="day-next" aria-label="次の日" ${state.date >= TODAY ? 'disabled' : ''}>${icon('chevron-right')}</button></div>${state.date !== TODAY ? '<button class="text-button return-today" data-action="today">今日に戻る</button>' : ''}</div>`;
}
function focusHeading(title, withDate = true, description = '') {
  return `<div class="focus-heading"><div><h1>${title}</h1>${description ? `<p class="focus-description">${description}</p>` : ''}</div>${withDate ? dateNavigation() : ''}</div>`;
}
function renderHome() {
  return JournalView.renderHome();
}
function renderReview() {
  const tab = state.reviewTab;
  const content =
    tab === 'weight'
      ? `${chartPanel(true)}<details class="detail-disclosure" id="review-details" ${state.reviewDetailsOpen ? 'open' : ''}><summary>詳しい集計・履歴を見る ${icon('chevron-right')}</summary><div class="disclosure-content">${weightSummary()}</div></details>`
      : tab === 'calories'
        ? ReviewReports.calories()
        : ReviewReports.nutrition();
  return `<div class="focus-heading review-heading"><div><h1>記録をふり返る</h1></div>${tab === 'weight' ? dateNavigation() : ReviewReports.navigation()}</div><section class="focus-panel review-panel">${sectionSwitch(
    'review-kind',
    [
      ['weight', '体重'],
      ['calories', 'カロリー'],
      ['nutrition', '栄養'],
    ],
    tab,
    'ふり返る内容',
  )}<div class="review-content ${tab}" id="review-kind-content" role="tabpanel" aria-labelledby="review-kind-${tab}">${tab === 'weight' ? '' : ReviewReports.controls()}${content}</div></section>`;
}
function primaryAchievementDay() {
  const days = data.achievement?.dailyResults || [];
  if (!days.length) return null;
  return days.find((d) => d.date === TODAY) || days[0];
}
function shortDateLabel(isoDate) {
  if (isoDate === TODAY) return '今日';
  const d = dayDate(isoDate);
  return `${d.getMonth() + 1}/${d.getDate()}`;
}
function achievementBanner() {
  const days = data.achievement?.dailyResults || [];
  const main = primaryAchievementDay();
  if (!main) {
    return `<div class="achievement-banner empty"><div><strong>日別の提案達成率</strong><p>相談ページでメニューを提案してもらうと、日別の達成率がここに表示されます。</p></div></div>`;
  }
  const heading = main.date === TODAY ? '今日の提案達成率' : `${shortDateLabel(main.date)}の提案達成率`;
  const historyRows = days.length > 1
    ? `<div class="achievement-days" aria-label="日別の達成率">${days.slice(0, 7).map((d) => `<div class="achievement-day ${d.date === main.date ? 'current' : ''}"><span class="achievement-day-date">${esc(shortDateLabel(d.date))}</span><div class="achievement-day-track"><span style="width:${Math.min(100, Math.max(0, d.percent))}%"></span></div><strong>${d.percent}%</strong><small>${d.doneCount}/${d.totalCount}</small></div>`).join('')}</div>`
    : '';
  return `<div class="achievement-banner"><div class="achievement-head"><div><span class="achievement-eyebrow">${esc(heading)}</span><strong>${main.percent}<small>%</small></strong><span class="achievement-meta">${main.doneCount} / ${main.totalCount}項目（提案 ${main.proposalCount}件）</span></div></div><div class="achievement-track" role="progressbar" aria-valuenow="${main.percent}" aria-valuemin="0" aria-valuemax="100" aria-label="${esc(heading)} ${main.percent}%"><span style="width:${Math.min(100, Math.max(0, main.percent))}%"></span></div>${historyRows}</div>`;
}
function chatAchievementStrip() {
  const main = primaryAchievementDay();
  if (!main) return '';
  const label = main.date === TODAY ? '今日の提案達成率' : `${shortDateLabel(main.date)}の提案達成率`;
  return `<div class="chat-achievement-strip"><span>${icon('check')}${esc(label)} <strong>${main.percent}%</strong>（${main.doneCount}/${main.totalCount}項目）</span></div>`;
}
function initialWorkoutSets(item, checkState) {
  const saved = checkState?.actualSets?.[item.key];
  if (Number.isInteger(saved) && saved >= 1 && saved <= 99) return saved;
  if (Number.isInteger(item.recommendedSets) && item.recommendedSets >= 1 && item.recommendedSets <= 99) {
    return item.recommendedSets;
  }
  return 1;
}
function collectActualSets(form) {
  const result = {};
  for (const input of $$('input[name="actualSets"]', form)) {
    const key = input.dataset.key;
    const val = Number.parseInt(input.value, 10);
    if (key != null && Number.isInteger(val) && val >= 1 && val <= 99) {
      result[key] = val;
    }
  }
  return result;
}
function serializeCheckSnapshot(doneKeys, actualSets = {}) {
  const keys = [...doneKeys].sort().join(',');
  const sets = Object.keys(actualSets)
    .sort()
    .map((k) => `${k}:${actualSets[k]}`)
    .join(',');
  return `${keys}|${sets}`;
}
function mealCalorieMeta(item) {
  if (item.calories == null) return '';
  return `<div class="menu-cal-meta"><span class="menu-cal-badge">${icon('flame')}デモ値 約${fmt(item.calories)} kcal</span></div>`;
}
function workoutCalorieMeta(item, checkState, editable) {
  const sets = initialWorkoutSets(item, checkState);
  const perSet = item.caloriesPerSet;
  const total = perSet != null ? perSet * sets : null;
  const parts = [];
  if (perSet != null) {
    parts.push(`<span class="menu-cal-sub">1セット 約${fmt(perSet)} kcal</span>`);
  }
  if (item.recommendedSets != null) {
    parts.push(`<span class="menu-cal-sub">おすすめ ${item.recommendedSets}セット</span>`);
  }
  if (editable) {
    parts.push(
      `<label class="workout-sets-input"><span>実施</span><input type="number" name="actualSets" data-key="${esc(item.key)}" data-per-set="${perSet ?? ''}" min="1" max="99" value="${sets}" aria-label="${esc(item.name)}の実施セット数"><span>セット</span></label>`,
    );
  }
  if (total != null) {
    parts.push(
      `<span class="menu-cal-badge workout-cal-total" data-total-for="${esc(item.key)}">${icon('flame')}合計 約${fmt(total)} kcal</span>`,
    );
  }
  return parts.length ? `<div class="menu-cal-meta">${parts.join('')}</div>` : '';
}
function syncCheckFormDirty(form) {
  if (!form) return;
  const inputs = $$('input[name="doneKey"]', form);
  const doneKeys = inputs.filter((el) => el.checked).map((el) => el.value);
  const current = serializeCheckSnapshot(doneKeys, collectActualSets(form));
  const saved = form.dataset.savedSnapshot || '';
  const dirty = current !== saved;
  form.classList.toggle('is-dirty', dirty);
  const button = $('button[type="submit"]', form);
  if (button) button.classList.toggle('is-dirty', dirty);
  const status = $('.check-status', form);
  if (status) {
    if (dirty) {
      status.textContent = `未保存の変更あり（${doneKeys.length} / ${inputs.length}項目）`;
    } else {
      status.textContent = form.dataset.savedStatus || '';
    }
  }
}
function applySavedMenuCheck(exchangeId, result) {
  if (result.summary) data.achievement = result.summary;
  const checkState = result.checkState || null;
  for (const topic of ['meal', 'workout']) {
    for (const msg of data.chats[topic]) {
      if (msg.role === 'ai' && Number(msg.exchangeId) === Number(exchangeId)) {
        msg.checkState = checkState;
      }
    }
  }
  if (Number(data.recommendation.mealExchangeId) === Number(exchangeId)) {
    data.recommendation.mealCheck = checkState;
  }
  if (Number(data.recommendation.workoutExchangeId) === Number(exchangeId)) {
    data.recommendation.workoutCheck = checkState;
  }
}
function recommendationPanel() {
  const topic = state.recommendTab || 'meal',
    meal = topic === 'meal',
    items = data.recommendation[meal ? 'meals' : 'workouts'],
    exchangeId = data.recommendation[meal ? 'mealExchangeId' : 'workoutExchangeId'],
    check = data.recommendation[meal ? 'mealCheck' : 'workoutCheck'],
    doneSet = new Set(check?.doneKeys || []);
  const initialSetsMap = meal
    ? {}
    : Object.fromEntries(items.map((m) => [m.key, initialWorkoutSets(m, check)]));
  const savedSnapshot = serializeCheckSnapshot(doneSet, initialSetsMap);
  const savedStatus = check?.recorded
    ? `保存済み：${check.doneCount} / ${check.totalCount}項目（${check.percent}%）`
    : `未実施：0 / ${items.length}項目`;
  return `<section class="focus-panel menu-focus">${sectionSwitch(
    'recommend-tab',
    [
      ['meal', '食事'],
      ['workout', '運動'],
    ],
    topic,
    'メニューの種類',
  )}<div class="menu-content" id="recommend-tab-content" role="tabpanel" aria-labelledby="recommend-tab-${topic}">${achievementBanner()}<div class="menu-intro"><div><h2>今日の${meal ? '食事' : '運動'}メニュー</h2><p>最後に作成したメニューを表示しています。チェックを保存すると今日の記録にもカロリーが反映されます。</p></div></div>${items.length ? `<form class="chat-check-form" data-chat-check="true" data-exchange-id="${exchangeId ?? ''}" data-saved-snapshot="${esc(savedSnapshot)}" data-saved-status="${esc(savedStatus)}"><div class="recommend-list">${items.map((m, i) => `<article class="recommend-row ${doneSet.has(m.key) ? 'is-done' : ''}"><span class="menu-index">${meal ? m.type : String(i + 1).padStart(2, '0')}</span><div><h3>${esc(m.name)}</h3>${m.detail ? `<p>${esc(m.detail)}</p>` : ''}${meal ? mealCalorieMeta(m) : workoutCalorieMeta(m, check, Boolean(exchangeId))}</div><div class="recommend-actions">${exchangeId ? `<label class="check-toggle"><input type="checkbox" name="doneKey" value="${esc(m.key)}" ${doneSet.has(m.key) ? 'checked' : ''}>${icon('check')}<span>できた</span></label>` : ''}${videoLink(m.name, topic)}</div></article>`).join('')}</div>${exchangeId ? `<div class="menu-check-footer"><span class="check-status">${esc(savedStatus)}</span><button type="submit" class="button secondary check-save-btn">${icon('check')}実施チェックを保存</button></div>` : ''}</form>` : '<div class="record-empty"><p>まだメニューが決まっていません。</p><small>相談ページで「今日のおすすめは？」と送信すると作成できます。</small></div>'}</div></section>`;
}
function renderMenu() {
  return `${focusHeading('メニュー', false)}${recommendationPanel()}`;
}
function messageMenu(items, topic, exchangeId = null, checkState = null) {
  if (!items || !items.length) return '';
  const meal = topic === 'meal';
  const doneSet = new Set(checkState?.doneKeys || []);
  const rows = items
    .map((item) => {
      const sets = meal ? null : initialWorkoutSets(item, checkState);
      const itemCalories = meal
        ? item.calories
        : item.caloriesPerSet != null
          ? item.caloriesPerSet * sets
          : null;
      return `<div class="plan-item ${doneSet.has(item.key) ? 'is-done' : ''}">${exchangeId ? `<label class="check-toggle plan-check"><input type="checkbox" name="doneKey" value="${esc(item.key)}" ${doneSet.has(item.key) ? 'checked' : ''}>${icon('check')}<span>できた</span></label>` : ''}<div class="plan-body"><div class="plan-title">${item.type ? esc(item.type) + '：' : ''}${esc(item.name)}</div>${item.detail ? `<p>${esc(item.detail)}</p>` : ''}${meal ? mealCalorieMeta(item) : workoutCalorieMeta(item, checkState, Boolean(exchangeId))}<div class="plan-links">${videoLink(item.name, topic)}<button type="button" class="text-button" data-action="chat-record" data-name="${esc(item.name.slice(0, 100))}" data-kind="${topic}" data-calories="${itemCalories ?? ''}">記録に追加する ${icon('plus')}</button></div></div></div>`;
    })
    .join('');
  if (!exchangeId) return rows;
  const initialSetsMap = meal
    ? {}
    : Object.fromEntries(items.map((m) => [m.key, initialWorkoutSets(m, checkState)]));
  const savedSnapshot = serializeCheckSnapshot(doneSet, initialSetsMap);
  const savedStatus = checkState?.recorded
    ? `保存済み：${checkState.doneCount} / ${checkState.totalCount}項目（${checkState.percent}%）`
    : `未実施：0 / ${items.length}項目`;
  return `<form class="chat-check-form chat-menu-check" data-chat-check="true" data-exchange-id="${exchangeId}" data-saved-snapshot="${esc(savedSnapshot)}" data-saved-status="${esc(savedStatus)}">${rows}<div class="chat-check-footer"><span class="check-status">${esc(savedStatus)}</span><button type="submit" class="button secondary chat-check-save check-save-btn">${icon('check')}実施を保存</button></div></form>`;
}
function renderChat(topic) {
  const meal = topic === 'meal',
    messages = data.chats[topic],
    status = chatStatus[topic];
  return `<section class="focus-panel consult-shell" aria-label="${meal ? '食事' : '運動'}の相談">${sectionSwitch(
    'chat-topic',
    [
      ['meal', '食事'],
      ['workout', '運動'],
    ],
    topic,
    '相談する内容',
  )}<div class="chat-shell" id="chat-topic-content" role="tabpanel" aria-labelledby="chat-topic-${topic}">${chatAchievementStrip()}<div class="chat-messages" id="chat-messages" role="log" aria-label="相談の履歴" aria-live="polite"><div class="chat-bubble">${meal ? '使いたい食材、予算、調理に使える時間などを入力してください。' : '使える時間や器具、今日の体調などを入力してください。'}</div>${messages.map((m) => `<div class="chat-bubble ${m.role === 'user' ? 'user' : ''}">${m.sample ? '<small>デモAI・サンプル応答</small>' : ''}${esc(m.text)}${messageMenu(m.menu, topic, m.exchangeId, m.checkState)}</div>`).join('')}${status.busy ? '<div class="chat-bubble chat-thinking" role="status">返答を考えています…</div>' : ''}</div>${status.error ? `<p class="save-error" role="alert">${esc(status.error)}</p>${!status.loaded ? '<button class="text-button" data-action="retry-chat">会話の読み込みを再試行</button>' : ''}` : ''}<div class="prompt-chips">${(meal ? ['使いたい食材がある', 'コンビニで選びたい', '今日のおすすめは？'] : ['自宅で運動したい', '疲れている日の運動', '今日のおすすめは？']).map((s) => `<button data-action="prompt" data-value="${s}" ${status.busy ? 'disabled' : ''}>${s}</button>`).join('')}</div><form id="chat-form" class="chat-composer"><textarea name="message" rows="1" required maxlength="1000" placeholder="相談したい内容を入力" aria-label="相談したい内容" ${status.busy ? 'disabled' : ''}>${esc(status.draft)}</textarea><button type="submit" aria-label="メッセージを送る" ${status.busy ? 'disabled' : ''}>${icon('up')}</button></form></div></section>`;
}
function resizeChatInput() {
  const input = $('#chat-form textarea');
  if (!input) return;
  input.style.height = 'auto';
  const height = Math.min(input.scrollHeight, 160);
  input.style.height = height + 'px';
  input.style.overflowY = input.scrollHeight > 160 ? 'auto' : 'hidden';
}
function render() {
  $('#main').setAttribute('aria-busy', String(!ready && !loadError));
  if (!ready) {
    document.body.dataset.concept = 'timeline';
    syncTheme();
    $('#main').innerHTML =
      `${focusHeading('一日の流れ', false)}<div class="record-empty" role="status">${loadError ? `<p class="save-error">${esc(loadError)}</p><button class="button primary" data-action="reload">再読み込み</button>` : '記録を読み込んでいます…'}</div>`;
    hydrate();
    return;
  }
  document.body.dataset.concept = state.concept;
  $$('[data-action="demo-concept"]').forEach((el) => {
    const active = el.dataset.value === state.concept;
    el.classList.toggle('active', active);
    if (active) el.setAttribute('aria-current', 'true');
    else el.removeAttribute('aria-current');
  });
  const chat = state.page === 'meal' || state.page === 'workout',
    nav = chat ? 'consult' : state.page;
  const titles = {
    home: '毎日の記録',
    review: 'ふり返り',
    menu: 'メニュー',
    meal: '食事の相談',
    workout: '運動の相談',
  };
  $('#main').innerHTML =
    `<div class="${chat ? 'consult-page' : 'animate-in'}">${chat ? renderChat(state.page) : state.page === 'review' ? renderReview() : state.page === 'menu' ? renderMenu() : renderHome()}</div>`;
  $('#page-crumb').textContent = titles[state.page];
  $('#sidebar-name').textContent = data.profile.name;
  $$('[data-page]').forEach((e) => {
    const active = e.dataset.page === nav;
    e.classList.toggle('active', active);
    if (active) e.setAttribute('aria-current', 'page');
    else e.removeAttribute('aria-current');
  });
  syncTheme();
  document.title = `${titles[state.page]} — トレ食`;
  hydrate();
  resizeChatInput();
  if ($('#chat-messages')) $('#chat-messages').scrollTop = $('#chat-messages').scrollHeight;
}
function route() {
  const h = location.hash.slice(1) || 'home';
  state.page =
    h === 'assistant-meal' || h === 'assistant' || h === 'consult'
      ? 'meal'
      : h === 'assistant-workout'
        ? 'workout'
        : h === 'review' || h === 'progress'
          ? 'review'
          : h === 'menu'
            ? 'menu'
            : 'home';
  state.aiTab = state.page === 'workout' ? 'workout' : 'meal';
  if (h === 'progress') state.reviewTab = 'weight';
  if (state.page === 'meal' || state.page === 'workout') state.recommendTab = state.page;
  render();
  window.scrollTo({ top: 0, behavior: 'instant' });
}
function recordItem(kind, item = {}, number = 1) {
  const meal = kind === 'meal';
  const nutrients = JournalMetrics.nutrients.map((n) => [n.label, n.field]),
    filled = nutrients.filter(([, k]) => item[k] != null).length;
  return `<fieldset class="record-item" data-id="${item.id ?? ''}"><legend>項目 <span class="record-item-number">${number}</span></legend>
  <div class="record-item-heading"><button type="button" class="text-button danger" data-action="remove-record-item" ${item.id || number === 1 ? 'hidden' : ''}>この項目を削除 ${icon('x')}</button></div>
  <div class="form-grid"><label class="field full"><span>${meal ? '食べたもの・量' : '運動の内容'}</span><input name="name" required maxlength="100" value="${esc(item.name || '')}" placeholder="${meal ? '例：おにぎり2個' : '例：ベンチプレス 60kg'}"></label>${meal ? selectField('食事の区分', 'mealType', item.mealType || (item.id ? '区分なし' : state.concept === 'timeline' ? state.timelinePeriod : JournalMetrics.mealPeriod()), ['朝食', '昼食', '夕食', '間食', '区分なし']) : ''}${field(meal ? '摂取カロリー' : '消費カロリー', 'calories', item.calories ?? '', 'number', 'min="0" max="100000" placeholder="未入力"', 'kcal')}</div>
  ${meal ? `<details class="form-disclosure"><summary>栄養素も記録する <small>${filled ? filled + '項目入力済み' : '任意'}</small>${icon('chevron-right')}</summary><div class="nutrition-inputs">${nutrients.map(([label, name]) => field(label, name, item[name] ?? '', 'number', 'min="0" max="99999.9" step="0.1" placeholder="未入力"', 'g')).join('')}</div></details>` : ''}
  <div class="record-ai-tools"><button type="button" class="text-button calorie-lookup" data-action="estimate">${icon('sparkles')}AIで相談する</button><p class="ai-sample-hint">サンプルのカロリーを入力します（実際の栄養計算ではありません）。</p><p class="estimate-note" role="status" aria-live="polite"></p></div>
 </fieldset>`;
}
function openRecord(kind = 'meal', id = null, date = state.date, prefill = '', prefillCalories = null) {
  if (date > TODAY) {
    toast('未来の日付には記録できません。');
    return;
  }
  const meal = kind === 'meal',
    item = (meal ? rec(date).meals : rec(date).workouts).find(
      (x) => String(x.id) === String(id),
    ) || { name: prefill, calories: prefillCalories };
  modal(
    `${meal ? '食事' : '運動'}の${id ? '記録を編集' : '記録'}`,
    `<form id="record-form" data-kind="${kind}" data-id="${id || ''}" data-date="${date}">
  <p class="section-description">${dateText(date)}の記録</p>
  <div class="record-items">${recordItem(kind, item)}</div>
  <div class="record-batch-tools"><button type="button" class="button secondary" data-action="add-record-item">${icon('plus')}${meal ? '食事' : '運動'}を追加</button><button type="button" class="text-button" data-action="estimate-records">${icon('sparkles')}すべてのカロリーをAIで調べる</button></div>
  <p class="form-note">項目ごとにカロリーを入力し、まとめて保存できます。AIの推定値は目安です。確認してから保存してください。</p>
  <div class="form-actions">${id ? `<button type="button" class="danger" data-action="delete-record" data-kind="${kind}" data-date="${date}" data-id="${id}">この記録を削除</button>` : ''}<button type="button" class="button secondary" data-action="close">キャンセル</button><button type="submit" class="button primary">${icon('check')}記録を保存</button></div>
 </form>`,
  );
  syncRecordControls($('#record-form'));
}
async function saveRecordForm(form) {
  const kind = form.dataset.kind,
    key = kind === 'meal' ? 'meals' : 'workouts',
    date = form.dataset.date;
  if (date > TODAY) throw new Error('未来の日付には記録できません。');
  if (
    form.dataset.estimatingAll === 'true' ||
    $$('.record-item[data-estimating="true"]', form).length
  )
    throw new Error('AIの推定が終わってから保存してください。');
  const draft = structuredClone(rec(date));
  let lastItem;
  for (const row of $$('.record-item', form)) {
    const value = (name) => $(`[name="${name}"]`, row).value,
      id = row.dataset.id,
      name = value('name').trim(),
      index = id ? draft[key].findIndex((item) => String(item.id) === id) : -1;
    if (!name) throw new Error('各項目の内容を入力してください。');
    if (id && index < 0)
      throw new Error('記録が変更されています。再読み込みしてから編集してください。');
    const item = {
      ...(index >= 0 ? draft[key][index] : {}),
      id: id ? Number(id) : null,
      name,
      calories: value('calories') === '' ? null : Number(value('calories')),
    };
    if (kind === 'meal')
      Object.assign(item, {
        mealType: value('mealType') === '区分なし' ? '' : value('mealType'),
        ...Object.fromEntries(
          JournalMetrics.nutrients.map(({ field }) => [
            field,
            value(field) === '' ? null : Number(value(field)),
          ]),
        ),
      });
    if (index < 0) draft[key].push(item);
    else draft[key][index] = item;
    lastItem = item;
  }
  if (!lastItem) throw new Error('記録する項目を追加してください。');
  await saveDay(date, draft);
  state.logTab = kind;
  state.recordKind = kind;
  if (kind === 'meal') {
    state.timelinePeriod = lastItem.mealType || '区分なし';
    state.timelineAuto = state.timelinePeriod === JournalMetrics.mealPeriod();
  }
  closeSavedForm(form);
  toast('記録を保存しました');
}

document.addEventListener('click', async (e) => {
  const el = e.target.closest('[data-action]');
  if (!el) return;
  const d = el.dataset,
    a = d.action,
    v = d.value;
  try {
    switch (a) {
      case 'timeline-period':
        state.timelinePeriod = v;
        state.timelineAuto = false;
        render();
        $('[data-action="timeline-period"][data-value="' + v + '"]')?.focus({
          preventScroll: true,
        });
        if (v === '間食') window.GymBuddy?.exercise('curls');
        break;
      case 'buddy-pullup':
        window.GymBuddy?.exercise('pullup');
        break;
      case 'buddy-monkey-bars':
        window.GymBuddy?.exercise('monkey-bars');
        break;
      case 'timeline-now':
        state.timelinePeriod = JournalMetrics.mealPeriod();
        state.timelineAuto = true;
        render();
        $('[data-action="timeline-period"][data-value="' + state.timelinePeriod + '"]')?.focus({
          preventScroll: true,
        });
        break;
      case 'reload':
        await bootstrap();
        break;
      case 'retry-chat':
        await loadChat(state.aiTab);
        render();
        break;
      case 'videos':
        modal('参考動画', `<div id="journal-video-results"></div>`, '参考動画');
        window.suggestionVideos.mount($('#journal-video-results'), d.kind, d.name, { auto: false });
        break;
      case 'close':
        closeModal();
        break;
      case 'profile':
        openProfile();
        break;
      case 'choose-record':
        chooseRecord();
        break;
      case 'record':
        openRecord(d.kind || state.logTab);
        break;
      case 'edit-record':
        openRecord(d.kind, d.id, d.date || state.date);
        break;
      case 'weight':
        openWeight(d.date || state.date);
        break;
      case 'steps':
        openSteps(d.date || state.date);
        break;
      case 'record-kind':
        state.recordKind = v;
        if (v !== 'weight') state.logTab = v;
        render();
        $('#record-kind-' + v)?.focus({ preventScroll: true });
        break;
      case 'review-kind':
        state.reviewTab = v;
        state.reviewDetailsOpen = false;
        render();
        $('#review-kind-' + v)?.focus({ preventScroll: true });
        break;
      case 'review-jump':
        state.reviewTab = v;
        state.reviewPeriod = 'day';
        state.reviewDetailsOpen = false;
        if (state.page === 'review') render();
        else location.hash = 'review';
        break;
      case 'review-period':
        state.reviewPeriod = v;
        render();
        $('[data-action="review-period"][data-value="' + v + '"]')?.focus({ preventScroll: true });
        break;
      case 'review-measure':
        state.reviewMeasure = v;
        render();
        $('[data-action="review-measure"][data-value="' + v + '"]')?.focus({ preventScroll: true });
        break;
      case 'review-prev':
      case 'review-next': {
        const date = JournalMetrics.move(
          state.date,
          state.reviewPeriod,
          a === 'review-prev' ? -1 : 1,
        );
        state.date = date > TODAY ? TODAY : date;
        state.calendarMonth = state.date.slice(0, 7);
        render();
        $('[data-action="' + a + '"]')?.focus({ preventScroll: true });
        break;
      }
      case 'review-today':
        state.date = TODAY;
        state.calendarMonth = TODAY.slice(0, 7);
        render();
        break;
      case 'pick-day':
        if (d.date > TODAY) break;
        state.date = d.date;
        state.calendarMonth = d.date.slice(0, 7);
        render();
        $('.week-date.selected')?.focus({ preventScroll: true });
        break;
      case 'record-week-prev':
      case 'record-week-next': {
        let date = shift(state.date, a === 'record-week-prev' ? -7 : 7);
        if (date > TODAY) date = TODAY;
        state.date = date;
        state.calendarMonth = date.slice(0, 7);
        render();
        break;
      }
      case 'day-prev':
      case 'day-next': {
        let date = shift(state.date, a === 'day-prev' ? -1 : 1);
        if (date > TODAY) break;
        state.date = date;
        state.calendarMonth = date.slice(0, 7);
        render();
        break;
      }
      case 'calendar':
        state.calendarMonth = state.date.slice(0, 7);
        openCalendar();
        break;
      case 'month-prev':
      case 'month-next': {
        let dt = dayDate(state.calendarMonth + '-01');
        dt.setMonth(dt.getMonth() + (a === 'month-prev' ? -1 : 1));
        state.calendarMonth = iso(dt).slice(0, 7);
        if ($('#modal').open) openCalendar();
        else render();
        break;
      }
      case 'calendar-date':
        state.date = d.date;
        state.calendarMonth = d.date.slice(0, 7);
        closeModal();
        render();
        break;
      case 'select-date':
        state.date = d.date;
        state.calendarMonth = d.date.slice(0, 7);
        state.recordKind = state.reviewTab === 'weight' ? 'weight' : 'meal';
        if (state.page !== 'home') location.hash = 'home';
        else render();
        break;
      case 'calendar-today':
        closeModal();
        state.timelinePeriod = JournalMetrics.mealPeriod();
        state.timelineAuto = true;
        state.date = TODAY;
        state.calendarMonth = TODAY.slice(0, 7);
        render();
        break;
      case 'today':
        state.timelinePeriod = JournalMetrics.mealPeriod();
        state.timelineAuto = true;
        state.date = TODAY;
        state.calendarMonth = TODAY.slice(0, 7);
        render();
        break;
      case 'range':
        state.range = Number(v);
        render();
        break;
      case 'chart-type':
        state.chart = v;
        render();
        break;
      case 'log-tab':
        state.logTab = v;
        render();
        break;
      case 'chat-topic':
        location.hash = 'assistant-' + v;
        break;
      case 'recommend-tab':
        state.recommendTab = v;
        render();
        $('#recommend-tab-' + v)?.focus({ preventScroll: true });
        break;
      case 'prompt':
        chatStatus[state.aiTab].draft = v;
        $('#chat-form textarea').value = v;
        resizeChatInput();
        $('#chat-form textarea').focus();
        break;
      case 'chat-record':
        openRecord(
          d.kind,
          null,
          TODAY,
          d.name,
          d.calories === '' || d.calories == null ? null : Number(d.calories),
        );
        break;
      case 'add-record-item': {
        if (mutationBusy) break;
        const form = el.closest('form');
        $('.record-items', form).insertAdjacentHTML(
          'beforeend',
          recordItem(form.dataset.kind, {}, $$('.record-item', form).length + 1),
        );
        syncRecordControls(form);
        $('[name="name"]', $$('.record-item', form).at(-1)).focus();
        break;
      }
      case 'remove-record-item': {
        if (mutationBusy) break;
        const form = el.closest('form'),
          row = el.closest('.record-item');
        if (!row.dataset.id && $$('.record-item', form).length > 1) {
          row.remove();
          syncRecordControls(form);
          $('[data-action="add-record-item"]', form).focus();
        }
        break;
      }
      case 'estimate':
        await estimateCalories(el.closest('.record-item'));
        break;
      case 'estimate-records':
        await estimateRecordItems(el.closest('form'));
        break;
      case 'delete-record':
        modal(
          'この記録を削除しますか？',
          `<p class="modal-message">選択した記録を削除します。</p><div class="form-actions"><button class="button secondary" data-action="close">キャンセル</button><button class="button primary" data-action="do-delete-record" data-id="${d.id}" data-date="${d.date}" data-kind="${d.kind}">削除する</button></div>`,
        );
        break;
      case 'do-delete-record':
        await withMutation($('#modal-content'), async () => {
          const key = d.kind === 'meal' ? 'meals' : 'workouts',
            draft = structuredClone(rec(d.date));
          draft[key] = draft[key].filter((item) => String(item.id) !== d.id);
          await saveDay(d.date, draft);
          closeModal();
          render();
          toast('記録を削除しました');
        });
        break;
      case 'delete-weight':
        modal(
          '体重の記録を削除しますか？',
          `<p class="modal-message">${dateText(d.date)}の体重記録を削除します。</p><div class="form-actions"><button class="button secondary" data-action="close">キャンセル</button><button class="button primary" data-action="do-delete-weight" data-date="${d.date}">削除する</button></div>`,
        );
        break;
      case 'do-delete-weight':
        await withMutation($('#modal-content'), async () => {
          const draft = structuredClone(rec(d.date));
          draft.weight = null;
          await saveDay(d.date, draft);
          closeModal();
          render();
          toast('体重の記録を削除しました');
        });
        break;
      case 'theme':
        applyTheme(v);
        break;
      case 'reset-theme':
        applyTheme('#c92228');
        break;
      case 'logout':
        if (confirm('このブラウザのデモ記録・プロフィール・相談履歴を初期状態に戻しますか？')) { window.ToresyokuDemo.reset(); location.hash = 'home'; location.reload(); }
        break;
    }
  } catch (error) {
    toast(error.message);
  }
});

document.addEventListener('submit', async (e) => {
  const form = e.target;
  if (form.dataset?.chatCheck === 'true') {
    e.preventDefault();
    const exchangeId = Number(form.dataset.exchangeId);
    if (!exchangeId) return;
    await withMutation(form, async () => {
      const doneKeys = $$('input[name="doneKey"]:checked', form).map((el) => el.value);
      const actualSets = collectActualSets(form);
      const result = await remote.saveMenuCheck(exchangeId, doneKeys, actualSets);
      applySavedMenuCheck(exchangeId, result);
      const latestRecords = await remote.records();
      applySavedRecords(latestRecords, [TODAY]);
      render();
      toast(`実施チェックを保存し、記録へ反映しました（達成率 ${result.summary.percent}%）`);
    });
    return;
  }
  if (!['record-form', 'weight-form', 'steps-form', 'profile-form', 'chat-form'].includes(form.id))
    return;
  e.preventDefault();
  const o = Object.fromEntries(new FormData(form));
  if (form.id === 'chat-form') {
    const message = o.message.trim();
    if (message) await sendChat(message, /おすすめ|メニューを決め/.test(message));
    return;
  }
  await withMutation(form, async () => {
    if (form.id === 'record-form') {
      await saveRecordForm(form);
    }
    if (form.id === 'weight-form') {
      if (o.date > TODAY) throw new Error('未来の日付には記録できません。');
      const draft = structuredClone(rec(o.date));
      draft.weight = Number(o.weight);
      await saveDay(o.date, draft);
      state.date = o.date;
      state.calendarMonth = o.date.slice(0, 7);
      closeSavedForm(form);
      toast('体重を保存しました');
    }
    if (form.id === 'profile-form') {
      const profile = {
        name: o.name.trim(),
        age: Number(o.age),
        gender: o.gender,
        height: Number(o.height),
        goal: o.goal || '',
        environment: o.environment,
        activityLevel: o.activityLevel,
        allergy: o.allergy.trim(),
        targetWeight: o.targetWeight === '' ? null : Number(o.targetWeight),
        targetDate: o.targetDate || '',
        targetCalories: o.targetCalories === '' ? null : Number(o.targetCalories),
      };
      data.profile = await remote.saveProfile(profile);
      closeSavedForm(form);
      toast('プロフィールを保存しました');
    }
    if (form.id === 'steps-form') {
      const date = form.dataset.date,
        draft = structuredClone(rec(date));
      draft.steps = o.steps === '' ? null : Number(o.steps);
      await saveDay(date, draft);
      closeSavedForm(form);
      toast('歩数を保存しました');
    }
  });
});

document.addEventListener('input', (e) => {
  if (e.target.matches('#chat-form textarea')) {
    chatStatus[state.aiTab].draft = e.target.value;
    resizeChatInput();
  }
  if (e.target.matches('.chat-check-form input[name="actualSets"]')) {
    const form = e.target.closest('form');
    const key = e.target.dataset.key;
    const perSet = Number(e.target.dataset.perSet);
    const sets = Number.parseInt(e.target.value, 10);
    if (Number.isFinite(perSet) && e.target.dataset.perSet !== '' && Number.isInteger(sets) && sets >= 1 && sets <= 99) {
      const badge = $(`[data-total-for="${key}"]`, form);
      if (badge) badge.innerHTML = `${icon('flame')}合計 約${fmt(perSet * sets)} kcal`;
    }
    syncCheckFormDirty(form);
    return;
  }
  const row = e.target.closest('.record-item');
  if (row && ['name', 'calories'].includes(e.target.name)) {
    row.dataset.revision = String(Number(row.dataset.revision || 0) + 1);
    if (row.dataset.estimating !== 'true') $('.estimate-note', row).textContent = '';
  }
});
window.addEventListener('resize', resizeChatInput);
document.addEventListener('change', (e) => {
  if (e.target.id === 'custom-color') applyTheme(e.target.value);
  if (e.target.matches('.chat-check-form input[name="doneKey"]')) {
    syncCheckFormDirty(e.target.closest('form'));
  }
});
document.addEventListener('keydown', (e) => {
  if (
    e.target.matches('#chat-form textarea') &&
    e.key === 'Enter' &&
    !e.shiftKey &&
    !e.isComposing
  ) {
    e.preventDefault();
    e.target.form.requestSubmit();
  }
});
$('#modal').addEventListener('click', (e) => {
  if (e.target === $('#modal')) {
    let b = e.target.getBoundingClientRect();
    if (e.clientX < b.left || e.clientX > b.right || e.clientY < b.top || e.clientY > b.bottom)
      closeModal();
  }
});
document.addEventListener(
  'toggle',
  (e) => {
    if (e.target.isConnected) {
      if (e.target.id === 'review-details') state.reviewDetailsOpen = e.target.open;
      if (e.target.id === 'companion-journal') state.companionLogOpen = e.target.open;
    }
  },
  true,
);
document.addEventListener('keydown', (e) => {
  const group = e.target.closest('.focus-switch');
  if (!group || !['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(e.key)) return;
  const tabs = $$('[role="tab"]', group),
    index = tabs.indexOf(e.target);
  if (index < 0) return;
  e.preventDefault();
  const next =
    e.key === 'Home'
      ? 0
      : e.key === 'End'
        ? tabs.length - 1
        : (index + (e.key === 'ArrowRight' ? 1 : -1) + tabs.length) % tabs.length;
  tabs[next].click();
});
let lastClockPeriod = JournalMetrics.mealPeriod();
function refreshClock(resume = false) {
  if (document.hidden || $('#modal').open) return;
  const now = JournalMetrics.clock(),
    period = JournalMetrics.mealPeriod(),
    previousToday = TODAY,
    dayChanged = now.date !== TODAY;
  TODAY = now.date;
  let changed = dayChanged;
  if (dayChanged && state.date === previousToday && state.page === 'home') {
    state.date = TODAY;
    state.calendarMonth = TODAY.slice(0, 7);
    state.timelineAuto = true;
  }
  if (state.page === 'home' && state.date === TODAY) {
    if (resume && !state.timelineAuto) {
      state.timelineAuto = true;
      changed = true;
    }
    if (state.timelineAuto && state.timelinePeriod !== period) {
      state.timelinePeriod = period;
      changed = true;
    }
    if (lastClockPeriod !== period && state.concept === 'timeline') changed = true;
  }
  lastClockPeriod = period;
  if (changed) render();
}
document.addEventListener('visibilitychange', () => {
  if (!document.hidden) refreshClock(true);
});
window.addEventListener('pageshow', (e) => {
  if (e.persisted) refreshClock(true);
});
setInterval(() => refreshClock(), 60000);
window.addEventListener('hashchange', route);
route();
bootstrap();


document.getElementById('demo-info').addEventListener('click', () => {
  const c = window.ToresyokuDemo.context(state.aiTab || 'meal');
  modal('デモの仕組み', `<p class="section-description">本番版の操作とAPIのデータ形式を維持しています。サーバーのAPIをブラウザ内で再現し、外部AIは模擬応答、DBは端末内の保存に置き換えています。</p><div class="demo-flow">
    <div><strong>相談に使うデータ</strong><small>プロフィール、体重の直近14日間（${c.weights.length}件）、食事・運動の直近7日間（${c.activities.length}件）、相談履歴の直近6往復（${c.history.length / 2}往復）、提案の達成率（${c.achievement.totalCount ? c.achievement.percent + '%' : '未提案'}）</small></div>
    <div><strong>① 相談 → ② 模擬AIが文脈を確認</strong><small>希望・運動環境や最近の記録から、デモ用のルールで内容を選びます。生成AIへの送信はありません。</small></div>
    <div><strong>③ メニュー提案 → ④ 実施チェック</strong><small>通常と同じ形式でメニューを表示し、保存した実施項目は記録へ反映します。</small></div>
    <div><strong>⑤ 振り返り → ⑥ 次回の相談</strong><small>達成率・記録・履歴を次の相談の文脈に含めます。カロリーは架空の機能確認用データです。</small></div>
  </div><p class="form-note">デモなので個人情報を入力しないでください。保存情報はこの端末の同じブラウザだけに残ります。</p><button class="button primary" data-action="close">閉じる</button>`, '体験デモ');
});
