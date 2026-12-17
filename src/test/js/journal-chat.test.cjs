const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const JournalApi=require('../../main/resources/static/js/dashboard/live-api.js');
const JournalMetrics=require('../../main/resources/static/js/dashboard/metrics.js');

async function dashboard(topic='meal'){
 const nodes=new Map(),pending=[];
 const element=()=>({innerHTML:'',textContent:'',dataset:{},style:{setProperty(){}},
  classList:{add(){},remove(){},toggle(){}},setAttribute(){},removeAttribute(){},
  addEventListener(){},focus(){},scrollTop:0,scrollHeight:100});
 const get=selector=>{if(!nodes.has(selector))nodes.set(selector,element());return nodes.get(selector)};
 const profile={displayName:'確認用',age:21,heightCm:171};
 const response=(body,ok=true)=>({ok,status:ok?200:503,json:async()=>body});
 const window={dashboardConfig:{accountId:'chat-test',profile,recordsUrl:'/records',profileUrl:'/profile',
  historyUrls:{meal:'/meal/history',workout:'/workout/history'},chatUrls:{meal:'/meal',workout:'/workout'}},
  addEventListener(){},scrollTo(){},dashboardApi:async(url,options)=>{
   if(url==='/records')return response([]);
   if(url==='/profile')return response(profile);
   if(url.endsWith('/history'))return response([{message:'前の相談',reply:'前の回答'}]);
   return new Promise(resolve=>pending.push({url,body:JSON.parse(options.body),
    reply:body=>resolve(response(body)),fail:()=>resolve(response({error:'通信に失敗しました。再送してください。'},false))}));
  }};
 const context=vm.createContext({window,JournalApi,JournalMetrics,
  document:{querySelector:get,querySelectorAll:()=>[],body:{dataset:{}},
   documentElement:element(),addEventListener(){}},location:{hash:'#assistant-'+topic},
  localStorage:{getItem(){return null}},setInterval(){},setTimeout(){},clearTimeout(){}});
 vm.runInContext(fs.readFileSync(path.join(__dirname,'../../main/resources/static/js/dashboard/app.js'),'utf8'),context);
 await new Promise(setImmediate);
 assert.equal(vm.runInContext('ready',context),true);
 return {run:code=>vm.runInContext(code,context),html:()=>get('#main').innerHTML,pending};
}

for(const topic of ['meal','workout'])test(`${topic}: sending immediately displays the user message, clears the draft and shows thinking below it`,async()=>{
 const app=await dashboard(topic);
 app.run(`chatStatus.${topic}.draft='次の相談';render()`);
 const sending=app.run("sendChat('次の相談')");
 const html=app.html(),user=html.indexOf('chat-bubble user'),thinking=html.indexOf('返答を考えています…');
 assert.ok(user>=0&&thinking>user);
 assert.match(html,/<textarea[^>]*disabled[^>]*><\/textarea>/);
 assert.doesNotMatch(html,/class="back-link"|<h1|data-action="chat-recommend"/);
 assert.match(html,/今日のおすすめは？/);
 assert.equal(app.pending.length,1);
 await app.run("sendChat('二重送信')");
 assert.equal(app.pending.length,1);
 app.pending[0].reply({reply:'新しい回答',recorded:[]});await sending;
 assert.deepEqual(JSON.parse(app.run(`JSON.stringify(data.chats.${topic}.map(m=>m.text))`)),['前の相談','前の回答','次の相談','新しい回答']);
 assert.doesNotMatch(app.html(),/返答を考えています/);
 assert.equal(app.run(`chatStatus.${topic}.draft`),'');
});

test('failed sends restore the draft and can be retried without duplicate messages',async()=>{
 const app=await dashboard();
 const first=app.run("sendChat('再送する内容')");app.pending[0].fail();await first;
 assert.match(app.html(),/role="alert">通信に失敗/);
 assert.equal(app.run('chatStatus.meal.draft'),'再送する内容');
 assert.equal(app.run('data.chats.meal.length'),2);
 const retry=app.run("sendChat(chatStatus.meal.draft)");
 assert.match(app.html(),/<textarea[^>]*><\/textarea>/);
 app.pending[1].reply({reply:'受け取りました',recorded:[]});await retry;
 assert.equal(app.run("data.chats.meal.filter(m=>m.text==='再送する内容').length"),1);
 assert.doesNotMatch(app.html(),/role="alert"|返答を考えています/);
});

test('a reply arriving after switching topics preserves the other draft and keeps the correct history',async()=>{
 const app=await dashboard();
 const sending=app.run("sendChat('<script>食事の相談</script>')");
 assert.match(app.html(),/&lt;script&gt;食事の相談&lt;\/script&gt;/);
 app.run("state.page='workout';state.aiTab='workout';chatStatus.workout.draft='運動の下書き';render()");
 app.pending[0].reply({reply:'食事の回答',recorded:[],meal:{dinner:'焼き魚'}});await sending;
 assert.equal(app.run('chatStatus.workout.draft'),'運動の下書き');
 assert.match(app.html(),/>運動の下書き<\/textarea>/);
 assert.doesNotMatch(app.html(),/食事の回答/);
 assert.equal(app.run('data.chats.meal.at(-1).menu[0].name'),'焼き魚');
 assert.equal(app.run('data.chats.workout.length'),2);
});

