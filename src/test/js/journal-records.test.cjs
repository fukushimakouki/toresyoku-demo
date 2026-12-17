const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const JournalApi=require('../../main/resources/static/js/dashboard/live-api.js');
const JournalMetrics=require('../../main/resources/static/js/dashboard/metrics.js');

// Row-scoped controls let the real dashboard handlers run without a browser dependency.
async function editor(kind='meal',initial={weight:65,steps:1234,meals:[],workouts:[]}){
 const nodes=new Map(),events=new Map(),requests=[];
 const element=()=>({innerHTML:'',textContent:'',dataset:{},value:'',disabled:false,hidden:false,isConnected:true,
  style:{setProperty(){}},classList:{add(){},remove(){},toggle(){}},setAttribute(){},removeAttribute(){},
  addEventListener(){},focus(){this.focused=true},scrollHeight:100,showModal(){},close(){}});
 const get=selector=>{if(!nodes.has(selector))nodes.set(selector,element());return nodes.get(selector)};
 const date='2026-10-25',profile={displayName:'確認用',heightCm:170};
 const response=(body,ok=true)=>({ok,status:ok?200:503,json:async()=>body});
 const window={dashboardConfig:{accountId:'record-test',profile,recordsUrl:'/records',profileUrl:'/profile',estimateUrl:'/estimate',
  historyUrls:{meal:'/meal/history',workout:'/workout/history'},chatUrls:{meal:'/meal',workout:'/workout'}},
  addEventListener(){},scrollTo(){},dashboardApi:async(url,options)=>{
   if(url==='/records'&&!options.method)return response([{date,...initial}]);
   if(url==='/profile')return response(profile);
   if(url.endsWith('/history'))return response([]);
   return new Promise(resolve=>requests.push({url,body:JSON.parse(options.body),
    reply:body=>resolve(response(body)),fail:()=>resolve(response({error:'通信に失敗しました。'},false))}));
  }};
 const context=vm.createContext({window,JournalApi,JournalMetrics,structuredClone,
  FormData:class { *[Symbol.iterator](){} },
  document:{querySelector:get,querySelectorAll:()=>[],createElement:element,body:{dataset:{}},documentElement:element(),
   addEventListener(type,fn){if(!events.has(type))events.set(type,[]);events.get(type).push(fn)}},
  location:{hash:'#assistant-meal'},localStorage:{getItem(){return null}},setInterval(){},setTimeout(){},clearTimeout(){}});
 const run=code=>vm.runInContext(code,context);
 vm.runInContext(fs.readFileSync(path.join(__dirname,'../../main/resources/static/js/dashboard/app.js'),'utf8'),context);
 await new Promise(setImmediate);
 run('render=()=>{}');
 const form={...element(),id:'record-form',dataset:{kind,date},rows:[],errors:[],
  append(note){this.errors.push(note);note.remove=()=>{this.errors=this.errors.filter(error=>error!==note)}}};
 const submit=element(),all=element(),add=element();
 for(const [button,action] of [[all,'estimate-records'],[add,'add-record-item']]){
  button.dataset.action=action;button.closest=selector=>selector==='form'?form:button;
 }
 const rowsContainer={insertAdjacentHTML(){addRow()}};
 form.querySelector=selector=>selector==='.save-error'?[...form.rows.map(row=>row.note),...form.errors].find(note=>note.isConnected&&(note.hasError||note.className==='save-error')):
  selector===':scope > .save-error'?form.errors.find(note=>note.className==='save-error'):
  ({'[type="submit"]':submit,'[data-action="estimate-records"]':all,
  '[data-action="add-record-item"]':add,'.record-items':rowsContainer}[selector]??null);
 form.querySelectorAll=selector=>selector==='.record-item'?form.rows:
  selector==='.record-item[data-estimating="true"]'?form.rows.filter(row=>row.dataset.estimating==='true'):
  selector==='button,input[type=submit]'?[submit,all,add,...form.rows.flatMap(row=>[row.estimate,row.removeButton])]:[];
 function addRow(values={}){
  const controls=Object.fromEntries(['name','calories','mealType',...JournalMetrics.nutrients.map(n=>n.field)].map(name=>[name,{...element(),name,value:String(values[name]??(name==='mealType'?'昼食':'')),matches:()=>false}]));
  const row={...element(),dataset:{id:values.id?String(values.id):''},controls,estimate:element(),removeButton:element(),note:element(),number:element()};
  row.note.classList={add(name){if(name==='save-error')row.note.hasError=true},remove(name){if(name==='save-error')row.note.hasError=false}};
  row.note.remove=()=>{row.note.isConnected=false};
  row.querySelector=selector=>selector.startsWith('[name="')?controls[selector.slice(7,-2)]:
   ({'.estimate-note':row.note.isConnected?row.note:null,'.record-item-number':row.number,'[data-action="estimate"]':row.estimate,'[data-action="remove-record-item"]':row.removeButton}[selector]??null);
  row.closest=()=>form;
  row.remove=()=>{row.isConnected=false;form.rows=form.rows.filter(item=>item!==row)};
  for(const control of Object.values(controls))control.closest=()=>row;
  for(const [button,action] of [[row.estimate,'estimate'],[row.removeButton,'remove-record-item']]){
   button.dataset.action=action;button.closest=selector=>selector==='form'?form:selector==='.record-item'?row:button;
  }
  form.rows.push(row);return row;
 }
 const dialog=get('#modal');dialog.open=true;dialog.close=()=>{dialog.open=false};
 nodes.set('#record-form',form);context.form=form;
 const emit=async(type,target)=>{for(const fn of events.get(type)||[])await fn({target,preventDefault(){}})};
 return {run,form,dialog,submit,all,add,addRow,requests,emit,
  replaceForm(){nodes.set('#record-form',element());dialog.open=true},
  async change(row,name,value){row.controls[name].value=value;await emit('input',row.controls[name])},
  estimate(row){return emit('click',row.estimate)},
  save(){return emit('submit',form)},
  saved(){return JSON.parse(run(`JSON.stringify(data.records['${date}'])`))}};
}

for(const kind of ['meal','workout'])test(`${kind}: each AI response fills only its own calorie input, including zero`,async()=>{
 const app=await editor(kind),first=app.addRow({name:'項目1'}),second=app.addRow({name:'項目2'});
 const a=app.estimate(first),b=app.estimate(second);
 assert.equal(app.requests.length,2);
 assert.deepEqual(app.requests.map(request=>request.body.description),['項目1','項目2']);
 assert.ok(app.requests.every(request=>request.body.type===kind));
 assert.equal(app.submit.disabled,true);
 app.requests[1].reply({calories:0});await b;
 assert.equal(second.controls.calories.value,'0');assert.equal(first.controls.calories.value,'');
 assert.equal(app.submit.disabled,true);
 app.requests[0].reply({calories:450});await a;
 assert.equal(first.controls.calories.value,'450');assert.equal(app.submit.disabled,false);
 assert.match(first.note.textContent,/450 kcalを入力/);
});

test('editing a description or manually entering calories prevents a late estimate from overwriting the input',async()=>{
 for(const field of ['name','calories']){
  const app=await editor(),row=app.addRow({name:'おにぎり',calories:200});
  const pending=app.estimate(row);await app.change(row,field,field==='name'?'おにぎり3個':'350');
  app.requests[0].reply({calories:180});await pending;
  assert.equal(row.controls.calories.value,field==='name'?'200':'350');
  assert.match(row.note.textContent,/入力が変わった/);
 }
});

test('bulk estimation keeps successful values, isolates failures and allows a failed item to be retried',async()=>{
 const app=await editor(),first=app.addRow({name:'ごはん'}),second=app.addRow({name:'みそ汁',calories:70});
 const pending=app.emit('click',app.all);
 app.requests[0].reply({calories:250});await new Promise(setImmediate);
 assert.equal(app.requests.length,2);assert.equal(app.submit.disabled,true);
 app.requests[1].fail();await pending;
 assert.equal(first.controls.calories.value,'250');assert.equal(second.controls.calories.value,'70');
 assert.match(second.note.textContent,/通信に失敗/);assert.equal(app.submit.disabled,false);
 const retry=app.estimate(second);app.requests[2].reply({calories:80});await retry;
 assert.equal(second.controls.calories.value,'80');
});

test('adding and removing rows preserves other inputs and never removes the last row',async()=>{
 const app=await editor(),first=app.addRow({name:'ごはん',calories:250});
 await app.emit('click',app.add);assert.equal(app.form.rows.length,2);
 assert.equal(first.controls.name.value,'ごはん');assert.equal(first.controls.calories.value,'250');
 await app.emit('click',first.removeButton);
 assert.equal(app.form.rows.length,1);assert.equal(app.form.rows[0].number.textContent,'1');
 assert.equal(app.form.rows[0].removeButton.hidden,true);
 await app.emit('click',app.form.rows[0].removeButton);assert.equal(app.form.rows.length,1);
});

for(const kind of ['meal','workout'])test(`${kind}: all items save in one request while retaining existing daily records`,async()=>{
 const initial={weight:65,steps:1234,meals:[{id:5,name:'朝ごはん',calories:300,mealType:'朝食',quantity:'1杯'}],workouts:[{id:9,name:'散歩',calories:100,minutes:30}]};
 const app=await editor(kind,initial);
 app.addRow({name:'新しい項目1',calories:0,proteinG:10});app.addRow({name:'新しい項目2'});
 const save=app.save();assert.equal(app.requests.length,1);
 const payload=app.requests[0].body,key=kind==='meal'?'meals':'workouts',other=kind==='meal'?'workouts':'meals';
 assert.equal(payload[key].length,3);assert.equal(payload[other].length,1);
 assert.equal(payload[key][1].calories,0);assert.equal(payload[key][2].calories,null);
 if(kind==='meal'){assert.equal(payload.meals[1].proteinG,10);assert.equal(payload.meals[2].proteinG,null)}
 assert.equal(payload.weight,65);assert.equal(payload.steps,1234);
 const saved={...payload,[key]:payload[key].map((item,index)=>({...item,id:item.id??100+index}))};
 app.requests[0].reply(saved);await save;
 assert.equal(app.saved()[key].length,3);assert.equal(app.saved()[key][1].id,101);
});

test('editing an existing item and adding another preserves its ID and hidden details',async()=>{
 const app=await editor('meal',{weight:65,steps:0,meals:[{id:5,name:'ごはん',calories:200,mealType:'昼食',quantity:'1杯'}],workouts:[]});
 app.run('var sentDay; var originalSaveDay=remote.saveDay; remote.saveDay=(date,day)=>{sentDay=structuredClone(day);return originalSaveDay(date,day)}');
 app.addRow({id:5,name:'ごはん大盛り',calories:300});app.addRow({name:'みそ汁',calories:60});
 const pending=app.save();const body=app.requests[0].body;
 assert.equal(body.meals.length,2);assert.equal(body.meals[0].id,5);
 assert.equal(app.run('sentDay.meals[0].quantity'),'1杯');
 app.requests[0].reply({...body,meals:body.meals.map((item,index)=>({...item,id:item.id??101,...(index===0?{quantity:'1杯'}:{})}))});await pending;
 assert.equal(app.saved().meals[0].quantity,'1杯');
 assert.equal(app.saved().steps,0);
});

test('failed batch saves retain all inputs and retry without adding duplicate items',async()=>{
 const app=await editor(),first=app.addRow({name:'ごはん',calories:250}),second=app.addRow({name:'みそ汁',calories:60});
 let pending=app.run('saveRecordForm(form)');app.requests[0].fail();await assert.rejects(pending,/通信に失敗/);
 assert.equal(app.saved().meals.length,0);assert.equal(first.controls.calories.value,'250');assert.equal(second.controls.name.value,'みそ汁');
 pending=app.run('saveRecordForm(form)');assert.equal(app.requests[1].body.meals.length,2);
 app.requests[1].reply(app.requests[1].body);await pending;assert.equal(app.saved().meals.length,2);
});

test('blank rows and pending estimates cannot be saved, and closed forms ignore AI replies',async()=>{
 const app=await editor(),row=app.addRow({name:'ごはん'});app.addRow();
 await assert.rejects(app.run('saveRecordForm(form)'),/各項目の内容/);assert.equal(app.requests.length,0);
 const estimate=app.estimate(row);
 await assert.rejects(app.run('saveRecordForm(form)'),/推定が終わって/);
 app.run('closeModal()');assert.equal(app.form.isConnected,true);
 app.requests[0].reply({calories:250});await estimate;
 assert.equal(row.controls.calories.value,'');
});

for(const close of ['cancel','native','reopen'])test(`${close}: closing a connected dialog stops bulk estimates and ignores late responses`,async()=>{
 const app=await editor(),first=app.addRow({name:'ごはん',calories:200}),second=app.addRow({name:'みそ汁',calories:70});
 const pending=app.emit('click',app.all);assert.equal(app.requests.length,1);
 if(close==='native')app.dialog.close();else app.run('closeModal()');
 assert.equal(app.form.isConnected,true);
 if(close==='reopen')app.replaceForm();
 app.requests[0].reply({calories:250});await new Promise(setImmediate);
 assert.equal(app.requests.length,1);await pending;
 assert.equal(first.controls.calories.value,'200');assert.equal(second.controls.calories.value,'70');
});

test('late errors from a closed dialog do not update its hidden form',async()=>{
 const app=await editor(),row=app.addRow({name:'ごはん',calories:200});
 const pending=app.estimate(row),note=row.note.textContent;
 app.dialog.close();app.requests[0].fail();await pending;
 assert.equal(row.note.textContent,note);assert.equal(row.controls.calories.value,'200');
});

test('a failed save after an AI failure preserves the row status for editing and retrying',async()=>{
 const app=await editor(),row=app.addRow({name:'ごはん',calories:200});
 let pending=app.estimate(row);app.requests[0].fail();await pending;
 assert.equal(row.note.hasError,true);
 pending=app.save();app.requests[1].fail();await pending;
 assert.equal(row.note.isConnected,true);assert.equal(app.form.errors.length,1);
 await app.change(row,'name','ごはん大盛り');assert.equal(row.note.textContent,'');
 pending=app.estimate(row);app.requests[2].reply({calories:350});await pending;
 assert.equal(row.controls.calories.value,'350');assert.match(row.note.textContent,/350 kcalを入力/);
 pending=app.save();app.requests[3].fail();await pending;
 assert.equal(row.note.isConnected,true);assert.equal(app.form.errors.length,1);
 assert.equal(row.controls.calories.value,'350');
});

test('missing and invalid estimates never replace recorded calories with a fabricated zero',async()=>{
 for(const calories of [null,-1,100001,'300']){
  const app=await editor(),row=app.addRow({name:'ごはん',calories:250});
  const pending=app.estimate(row);app.requests[0].reply({calories});await pending;
  assert.equal(row.controls.calories.value,'250');assert.match(row.note.textContent,/推定できませんでした/);
  assert.equal(app.submit.disabled,false);
 }
});

