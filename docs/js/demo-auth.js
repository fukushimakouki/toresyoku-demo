/* Public demonstration only. No real authentication, passwords, or server requests.
 * The fixed password is intentionally public and never persisted. Each fictional
 * account's profile and records are saved in a separate browser-storage key. */
(function(root, factory) {
  const create = factory();
  if (typeof module === 'object' && module.exports) module.exports = create;
  else root.ToresyokuDemoAuth = create(root.localStorage, root.sessionStorage);
})(typeof globalThis !== 'undefined' ? globalThis : this, function() {
  const PREFIX = 'toresyoku-public-demo-state-v1';
  const SESSION = 'toresyoku-public-demo-session-v2', PENDING = SESSION + ':pending';
  const PASSWORD = 'demo1234', DEFAULT = 'public-demo';
  const idPattern = /^[a-zA-Z0-9_]{3,50}$/;
  const accountFor = id => id === 'demo' ? DEFAULT : 'user-' + id;
  const storeKey = account => account === DEFAULT ? PREFIX : PREFIX + ':' + account;
  const num = value => value === '' || value == null ? null : Number(value);
  return function create(storage, session) {
    function exists(account) {
      if (account === DEFAULT) return true;
      if (!account.startsWith('user-') || !idPattern.test(account.slice(5))) return false;
      try { return JSON.parse(storage.getItem(storeKey(account)))?.version === 1; } catch { return false; }
    }
    function current() {
      try { const account = session.getItem(SESSION); return account && exists(account) ? account : null; }
      catch { return null; }
    }
    function login(id, password) {
      const account = accountFor(id);
      if (!idPattern.test(id) || password !== PASSWORD || !exists(account)) return false;
      session.setItem(SESSION, account);
      session.removeItem(PENDING);
      return true;
    }
    function register(fields) {
      const loginId = String(fields.loginId || '').trim();
      if (!idPattern.test(loginId)) throw Error('ユーザーIDは半角英数字・_ で3〜50文字にしてください。');
      const account = accountFor(loginId);
      if (exists(account)) throw Error('このユーザーIDは登録済みです。');
      if (fields.password !== PASSWORD || fields.passwordConfirm !== PASSWORD) throw Error('公開デモ専用の固定パスワードを使用してください。');
      const age=num(fields.age), heightCm=num(fields.heightCm), gender=fields.gender, environment=fields.environment, activityLevel=fields.activityLevel;
      if (!Number.isInteger(age) || age<15 || age>90 || !Number.isInteger(heightCm) || heightCm<100 || heightCm>250 || !['男性','女性','回答しない'].includes(gender) || !['自宅（自重トレのみ）','自宅（ダンベルあり）','ジムに通える','外を走れる'].includes(environment) || !['座って過ごすことが多い','通学・買い物などで歩く','立ち仕事や体を動かす仕事が多い'].includes(activityLevel)) throw Error('基本情報の必須項目を確認してください。');
      const goal=fields.goal||'', targetWeightKg=num(fields.targetWeightKg), targetCalories=num(fields.targetCalories), targetDate=fields.targetDate||null;
      if (!['','体を絞りたい','筋肉をつけたい','体重を増やしたい','健康を維持したい'].includes(goal) || targetWeightKg!==null&&(!Number.isFinite(targetWeightKg)||targetWeightKg<30||targetWeightKg>200) || targetCalories!==null&&(!Number.isInteger(targetCalories)||targetCalories<500||targetCalories>10000) || targetDate!==null&&(!/^\d{4}-\d{2}-\d{2}$/.test(targetDate)||!Number.isFinite(Date.parse(targetDate)))) throw Error('目標の項目を確認してください。');
      const displayName=String(fields.displayName||'').trim()||loginId, allergy=String(fields.allergy||'').trim();
      if(displayName.length>50||allergy.length>200)throw Error('文字数を確認してください。');
      const profile={displayName,age,gender,heightCm,activityLevel,environment,allergy,goal,targetWeightKg,targetDate,targetCalories};
      // New accounts begin empty, as in the original. The prefilled demo account retains sample history.
      const data={version:1,nextId:1,profile,records:{},chats:{meal:[],workout:[]},links:{}};
      storage.setItem(storeKey(account), JSON.stringify(data));
      session.setItem(PENDING, loginId);
      return account;
    }
    function pendingId() { try{return session.getItem(PENDING)||'demo';}catch{return 'demo';} }
    function logout() { session.removeItem(SESSION); session.removeItem(PENDING); }
    return {current,login,register,pendingId,logout};
  };
});
