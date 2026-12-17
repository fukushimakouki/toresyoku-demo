const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const JournalApi=require('../../main/resources/static/js/dashboard/live-api.js');
const JournalMetrics=require('../../main/resources/static/js/dashboard/metrics.js');

const script=name=>fs.readFileSync(path.join(__dirname,'../../main/resources/static/js/dashboard',name),'utf8');

// Loads the real dashboard (app.js + journal.js) without companion.js, optionally with a GymBuddy spy,
// to check that the gym-buddy hooks never get in the way of recording.
async function dashboard({buddy}={}){
 const nodes=new Map(),events=new Map(),saved=[];
 const element=()=>({innerHTML:'',textContent:'',dataset:{},value:'',disabled:false,hidden:false,isConnected:true,
  style:{setProperty(){}},classList:{add(){},remove(){},toggle(){}},setAttribute(){},removeAttribute(){},
  addEventListener(){},focus(){},showModal(){},close(){}});
 const get=selector=>{if(!nodes.has(selector))nodes.set(selector,element());return nodes.get(selector)};
 const date='2026-10-25',profile={displayName:'確認用',heightCm:170};
 const response=body=>({ok:true,status:200,json:async()=>body});
 const window={dashboardConfig:{accountId:'buddy-test',profile,recordsUrl:'/records',profileUrl:'/profile',estimateUrl:'/estimate',
  historyUrls:{meal:'/meal/history',workout:'/workout/history'},chatUrls:{meal:'/meal',workout:'/workout'}},
  addEventListener(){},scrollTo(){},dashboardApi:async(url,options={})=>{
   if(url==='/records'&&options.method==='PUT'){const body=JSON.parse(options.body);saved.push(body);return response(body)}
   if(url==='/records')return response([{date,weight:null,steps:null,meals:[],workouts:[]}]);
   if(url==='/profile')return response(profile);
   if(url.endsWith('/history'))return response([]);
   return response({});
  }};
 if(buddy)window.GymBuddy=buddy;
 const context=vm.createContext({window,JournalApi,JournalMetrics,structuredClone,
  FormData:class { *[Symbol.iterator](){} },
  document:{querySelector:get,querySelectorAll:()=>[],createElement:element,body:{dataset:{}},documentElement:element(),
   addEventListener(type,fn){if(!events.has(type))events.set(type,[]);events.get(type).push(fn)}},
  location:{hash:'#home'},localStorage:{getItem(){return null},setItem(){}},setInterval(){},setTimeout(){},clearTimeout(){}});
 const run=code=>vm.runInContext(code,context);
 // Browsers share one global for window and scripts; this sandbox does not, so expose JournalView by hand.
 run(script('journal.js'));
 run('var JournalView=window.JournalView');
 run(script('app.js'));
 await new Promise(setImmediate);
 run('render=()=>{}');
 const click=async(action,value)=>{
  const el={dataset:{action,...(value===undefined?{}:{value})}};
  for(const fn of events.get('click')||[])await fn({target:{closest:()=>el},preventDefault(){}});
 };
 return {run,click,saved,date};
}

test('record card shows the monkey-bars and pull-up buttons, and 間食 keeps its accessible name',async()=>{
 const app=await dashboard();
 const html=app.run('state.recordKind="meal";JournalView.renderHome()');
 assert.match(html,/data-action="buddy-monkey-bars"/);
 assert.match(html,/data-action="buddy-pullup"/);
 assert.match(html,/aria-label="間食 0件の記録"/);
});

test('without companion.js, buddy actions are no-ops and saving a day still works',async()=>{
 const app=await dashboard();
 await app.click('timeline-period','間食');
 await app.click('buddy-pullup');
 await app.click('buddy-monkey-bars');
 assert.equal(app.run('state.timelinePeriod'),'間食');
 await app.run(`saveDay('${app.date}',{weight:60,steps:null,meals:[{name:'おにぎり',calories:200,mealType:'朝食'}],workouts:[]})`);
 assert.equal(app.saved.length,1);
 assert.equal(app.run(`data.records['${app.date}'].meals[0].name`),'おにぎり');
});

test('with companion.js loaded, saves are reported and buddy actions start the matching exercise',async()=>{
 const calls=[];
 const app=await dashboard({buddy:{report:(before,next,dates)=>calls.push(['report',dates]),exercise:kind=>calls.push(['exercise',kind]),settings:()=>''}});
 await app.click('timeline-period','間食');
 await app.click('buddy-pullup');
 await app.click('buddy-monkey-bars');
 await app.run(`saveDay('${app.date}',{weight:60,steps:null,meals:[],workouts:[]})`);
 assert.deepEqual(JSON.parse(JSON.stringify(calls)),[['exercise','curls'],['exercise','pullup'],['exercise','monkey-bars'],['report',[app.date]]]);
});

