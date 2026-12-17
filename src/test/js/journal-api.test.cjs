const {test}=require('node:test');
const assert=require('node:assert/strict');
const api=require('../../main/resources/static/js/dashboard/live-api.js');

test('day payload keeps persisted IDs and nulls without leaking UI-only fields',()=>{
 const day=api.serializeDay('2026-10-26',{weight:90,meals:[{id:12,name:' ごはん ',calories:0,mealType:'',proteinG:0,quantity:'1皿',detail:'既存メモ'}],workouts:[{id:null,name:'ウォーキング',calories:null,proteinG:99,minutes:30}]});
 assert.deepEqual(day,{date:'2026-10-26',weight:90,steps:null,meals:[{id:12,name:'ごはん',calories:0,mealType:null,proteinG:0,fatG:null,carbohydratesG:null,fiberG:null,saltG:null}],workouts:[{id:null,name:'ウォーキング',calories:null}]});
});
test('server-issued IDs replace new rows only after a successful save',async()=>{
 const draft={weight:null,meals:[{id:null,name:'朝食',calories:400,mealType:'朝食'}],workouts:[]};
 const calls=[];const remote=api.create({recordsUrl:'/api/records'},async(url,options)=>{
  calls.push([url,options]);return {ok:true,json:async()=>({date:'2026-10-26',...draft,meals:[{...draft.meals[0],id:81}]})};
 });
 const saved=await remote.saveDay('2026-10-26',draft);
 assert.equal(saved.meals[0].id,81);assert.equal(draft.meals[0].id,null);
 assert.equal(calls[0][1].method,'PUT');assert.equal(JSON.parse(calls[0][1].body).meals[0].id,null);
});
test('failed saves retain the caller draft and expose the server error',async()=>{
 const day={weight:null,meals:[{id:7,name:'サラダ',calories:200}],workouts:[]},before=structuredClone(day);
 const remote=api.create({recordsUrl:'/api/records'},async()=>({ok:false,status:409,json:async()=>({error:'別のタブで記録が更新されています'})}));
 await assert.rejects(()=>remote.saveDay('2026-10-26',day),/別のタブ/);assert.deepEqual(day,before);
});
test('profile maps every field and optional goals clear with null',async()=>{
 let submitted;
 const remote=api.create({profileUrl:'/api/dashboard-profile'},async(url,options)=>{
  submitted=JSON.parse(options.body);return {ok:true,json:async()=>submitted};
 });
 const profile={name:' ふくしま ',age:21,gender:'回答しない',height:171,goal:'健康を維持したい',environment:'外を走れる',activityLevel:'通学・買い物などで歩く',allergy:' 卵 ',targetWeight:null,targetDate:'',targetCalories:null};
 const saved=await remote.saveProfile(profile);
 assert.equal(submitted.displayName,'ふくしま');assert.equal(submitted.heightCm,171);assert.equal(submitted.targetDate,null);assert.equal(submitted.targetWeightKg,null);assert.equal(submitted.allergy,'卵');
 assert.deepEqual(saved,{...profile,name:'ふくしま',allergy:'卵'});
 assert.equal(submitted.activityLevel,profile.activityLevel);
});

test('steps survive meal and weight edits, including zero and clearing to null',async()=>{
 for(const steps of [10000,0,null]){
  const day={date:'2026-10-28',steps,weight:60,meals:[],workouts:[]};
  const loaded=api.recordToUi(day);loaded.meals.push({name:'朝食',calories:null});loaded.weight=61;
  assert.equal(api.serializeDay(day.date,loaded).steps,steps);
  let submitted;
  const remote=api.create({recordsUrl:'/records'},async(url,options)=>{submitted=JSON.parse(options.body);return {ok:true,json:async()=>submitted}});
  assert.equal((await remote.saveDay(day.date,loaded)).steps,steps);
  assert.equal(submitted.steps,steps);
 }
});
test('actual chat menus and sample flags survive loading and recommendation mapping',()=>{
 const meal={breakfast:'卵焼き',lunch:null,dinner:'焼き魚',breakfastCalories:320,dinnerCalories:540},checkState={recorded:true,doneKeys:['breakfast'],doneCount:1,totalCount:2,percent:50,actualSets:{}};
 const history=[{id:42,message:'夕飯を考えて',reply:'こちらです',sample:false,meal,checkState}];
 const messages=api.chatToUi('meal',history);
 assert.equal(messages[0].role,'user');assert.equal(messages[1].sample,false);
 assert.equal(messages[1].exchangeId,42);assert.deepEqual(messages[1].checkState,checkState);
 assert.deepEqual(messages[1].menu.map(x=>[x.key,x.type,x.name,x.calories]),[['breakfast','朝食','卵焼き',320],['dinner','夕食','焼き魚',540]]);
 assert.deepEqual(api.menuFromReply('workout',{training:[{name:'スクワット',sets:'10回×2',note:'ゆっくり',recommendedSets:2,caloriesPerSet:15}]}),[{key:'0',name:'スクワット',detail:'10回×2 ／ ゆっくり',recommendedSets:2,caloriesPerSet:15}]);
});
test('chat and calorie requests use the original authenticated endpoints',async()=>{
 const calls=[],remote=api.create({chatUrls:{workout:'/api/workout-chat'},chatChecksUrl:'/api/chat-checks',estimateUrl:'/api/calorie-estimate'},async(url,options)=>{calls.push([url,options.method||'GET',options.body?JSON.parse(options.body):null]);return {ok:true,json:async()=>({})};});
 await remote.chat('workout','自宅で運動したい',true);await remote.estimate('workout','徒歩30分',90);
 await remote.achievementSummary();await remote.saveMenuCheck(42,['breakfast'],{'0':2});
 assert.deepEqual(calls,[
  ['/api/workout-chat','POST',{message:'自宅で運動したい',generateMenu:true}],
  ['/api/calorie-estimate','POST',{type:'workout',description:'徒歩30分',weightKg:90}],
  ['/api/chat-checks/summary','GET',null],
  ['/api/chat-checks/42','PUT',{doneKeys:['breakfast'],actualSets:{'0':2}}]
 ]);
});

