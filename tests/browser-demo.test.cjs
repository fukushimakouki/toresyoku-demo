const test=require('node:test'),assert=require('node:assert/strict');
const create=require('../docs/js/demo-backend.js');
const JournalApi=require('../docs/js/dashboard/live-api.js');
const metrics=require('../docs/js/dashboard/metrics.js');
const store=()=>{const m=new Map();return {getItem:k=>m.get(k),setItem:(k,v)=>m.set(k,v),removeItem:k=>m.delete(k)}};
function client(storage=store()){
 const d=create(storage), api=JournalApi.create({recordsUrl:'/api/records',profileUrl:'/api/dashboard-profile',chatChecksUrl:'/api/chat-checks',estimateUrl:'/api/calorie-estimate',historyUrls:{meal:'/api/meal-chat/history',workout:'/api/workout-chat/history'},chatUrls:{meal:'/api/meal-chat',workout:'/api/workout-chat'}},d.request);return {api,d,storage};
}
test('sample profile, 14 day records and persistent day edits through original JournalApi',async()=>{
 const {api,d,storage}=client(),records=await api.records(),date=metrics.clock().date;
 assert.equal(Object.keys(records).length,14);assert.equal((await api.profile()).name,'体験ユーザー');
 records[date].steps=1234;records[date].meals.push({name:'確認用',calories:123});
 const saved=await api.saveDay(date,records[date]);assert.equal(saved.steps,1234);assert.ok(saved.meals.at(-1).id);
 const other=client(storage);assert.equal((await other.api.records())[date].meals.at(-1).name,'確認用');
 assert.notEqual((await client().api.records())[date].steps,1234);
 d.reset();assert.notEqual((await api.records())[date].steps,1234);
});
test('meal chat menu, check, record sync, duplicate prevention, remove and summary',async()=>{
 const {api,d}=client(),date=metrics.clock().date;
 const before=(await api.records())[date].meals.length;
 const m=await api.chat('meal','コンビニで選びたい 今日のおすすめ',true);
 assert.equal(m.sample,true);assert.match(m.reply,/コンビニ/);const menu=JournalApi.menuFromReply('meal',m);assert.equal(menu.length,3);
 let s=await api.saveMenuCheck(m.exchangeId,['breakfast']);assert.equal(s.summary.percent,33);
 assert.equal((await api.records())[date].meals.length,before+1);
 s=await api.saveMenuCheck(m.exchangeId,['breakfast']);assert.equal((await api.records())[date].meals.length,before+1);
 s=await api.saveMenuCheck(m.exchangeId,[]);assert.equal(s.summary.percent,0);assert.equal((await api.records())[date].meals.length,before);
 const next=await api.chat('meal','今日のおすすめは？',true);assert.match(next.reply,/前回の実施チェック/);assert.equal(d.context('meal').history.length,4);
 assert.equal((await api.history('meal')).length,2);
});
test('workout environment, actual sets and record calories',async()=>{
 const {api}=client(),date=metrics.clock().date,p=await api.profile();p.environment='ジムに通える';await api.saveProfile(p);
 const m=await api.chat('workout','今日のおすすめを教えて',true);assert.equal(m.training.length,3);assert.match(m.reply,/ジム/);
 let r=await api.saveMenuCheck(m.exchangeId,['0'],{'0':3});assert.equal(r.checkState.actualSets['0'],3);
 let row=(await api.records())[date].workouts.at(-1);assert.equal(row.calories,m.training[0].caloriesPerSet*3);
 r=await api.saveMenuCheck(m.exchangeId,['0'],{'0':1});assert.equal((await api.records())[date].workouts.at(-1).calories,m.training[0].caloriesPerSet);
 r=await api.saveMenuCheck(m.exchangeId,[],{'0':1});assert.ok(!(await api.records())[date].workouts.some(x=>x.id===row.id));
});
test('explicit record request, estimates and no record on suggestion',async()=>{
 const {api}=client(),date=metrics.clock().date,before=(await api.records())[date].meals.length;
 const reply=await api.chat('meal','おにぎりを食べたので記録して',false);assert.equal(reply.recorded.length,1);
 assert.equal((await api.records())[date].meals.length,before+1);
 const other=await api.chat('meal','おにぎりのおすすめを教えて',false);assert.equal(other.recorded.length,0);
 assert.equal((await api.records())[date].meals.length,before+1);
 const val=await api.estimate('meal','おにぎり',null);assert.equal(val.sample,true);assert.ok(val.calories>0);
 await assert.rejects(()=>api.estimate('meal','不明',null),/対象外/);
});
test('allergy, fatigue and pain handling; only local sample data',async()=>{
 const {api}=client();const p=await api.profile();p.allergy='卵アレルギー';await api.saveProfile(p);
 let m=await api.chat('meal','おすすめ',true);assert.equal(m.meal.breakfastCalories,null);assert.match(m.reply,/アレルギー/);
 m=await api.chat('workout','疲れている日の運動',true);assert.match(m.reply,/無理のない/);
 m=await api.chat('workout','膝が痛い',true);assert.equal(m.training,null);
});
test('future date validation; 7-day activities and recent proposal limits',async()=>{
 const {api,d}=client();await assert.rejects(()=>api.saveDay('2099-01-01',{weight:65,steps:0,meals:[],workouts:[]}),/日付/);
 assert.ok(d.context('meal').activities.length<=20);assert.ok(d.context('meal').weights.length<=14);
});

test('demo login and registration keep accounts isolated; no password persisted',async()=>{
 const storage=store(), session=store(), auth=require('../docs/js/demo-auth.js')(storage,session);
 assert.equal(auth.current(),null);assert.equal(auth.login('demo','wrong'),false);assert.equal(auth.login('demo','demo1234'),true);assert.equal(auth.current(),'public-demo');auth.logout();assert.equal(auth.current(),null);
 const fields={loginId:'example_123',password:'demo1234',passwordConfirm:'demo1234',displayName:'テスト',age:'21',gender:'回答しない',heightCm:'170',activityLevel:'通学・買い物などで歩く',environment:'ジムに通える'};
 const account=auth.register(fields);assert.equal(auth.pendingId(),'example_123');assert.equal(auth.login(fields.loginId,fields.password),true);assert.equal(auth.current(),account);
 const d=create(storage,account);assert.equal(d.context('meal').profile.displayName,'テスト');assert.equal(d.context('meal').weights.length,0);assert.equal(create(storage).context('meal').profile.displayName,'体験ユーザー');
 const saved=storage.getItem('toresyoku-public-demo-state-v1:'+account);assert.ok(!saved.includes('demo1234'));assert.throws(()=>auth.register(fields),/登録済み/);auth.logout();assert.equal(auth.current(),null);assert.equal(auth.login(fields.loginId,fields.password),true);
});
