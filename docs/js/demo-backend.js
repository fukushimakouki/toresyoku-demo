/*
 * トレ食 公開体験版 — 本番の REST 契約に合わせた端末内のデモ実装。
 * ネットワーク、実ユーザーDB、APIキー、生成AIは使わない。
 * 本番対応: ChatController → contextOf → AiPromptBuilder → GeminiService/AiResponseParser
 *              → ChatHistoryService / ChatMenuCheckService / DashboardRecordService
 * ここでは同じ入出力と文脈を用い、生成部分のみ決定的なサンプル選択に置換する。
 */
(function(root, factory) {
  const create = factory();
  if (typeof module === 'object' && module.exports) module.exports = create;
  else root.ToresyokuDemo = create(root.localStorage, root.dashboardConfig?.accountId);
})(typeof globalThis !== 'undefined' ? globalThis : this, function() {
  const KEY = 'toresyoku-public-demo-state-v1';
  const clone = x => JSON.parse(JSON.stringify(x));
  const today = () => {
    const p = Object.fromEntries(new Intl.DateTimeFormat('en-CA', { timeZone:'Asia/Tokyo',year:'numeric',month:'2-digit',day:'2-digit' }).formatToParts(new Date()).map(x=>[x.type,x.value]));
    return p.year+'-'+p.month+'-'+p.day;
  };
  const shift = (date, days) => { const d=new Date(date+'T12:00:00Z');d.setUTCDate(d.getUTCDate()+days);return d.toISOString().slice(0,10); };
  const emptyDay = date => ({date, weight:null, steps:null, meals:[], workouts:[]});
  const pct = (done,total) => total ? Math.round(done*100/total) : 0;
  const meals = [['breakfast','朝食'],['lunch','昼食'],['dinner','夕食']];
  const nutrients=['proteinG','fatG','carbohydratesG','fiberG','saltG'];
  function seed() {
    const data={version:1,nextId:1,profile:{displayName:'体験ユーザー',age:21,gender:'男性',heightCm:170,goal:'健康を維持したい',environment:'自宅（自重トレのみ）',allergy:'',targetWeightKg:null,targetDate:null,targetCalories:2200,activityLevel:'通学・買い物などで歩く'},records:{},chats:{meal:[],workout:[]},links:{}};
    const menu=[
      [['トースト・ヨーグルト',480,'朝食',18,16,62,4,1.2],['チキンと野菜の定食',680,'昼食',30,22,85,7,2.1],['焼き魚・ご飯・味噌汁',700,'夕食',31,24,88,6,2.3]],
      [['おにぎり・みそ汁',430,'朝食',12,8,72,3,1.4],['野菜と豚肉の丼',720,'昼食',30,25,93,6,2.5],['豆腐と野菜の定食',680,'夕食',27,22,91,8,2.1]],
      [['卵とトースト',510,'朝食',21,21,58,4,1.3],['そばと野菜のおかず',650,'昼食',24,16,90,6,2.3],['鶏肉と野菜のご飯',740,'夕食',32,23,98,7,2.1]],
    ];
    const weights=[66.8,67.1,66.9,67.2,67,66.8,66.9,67.1,66.9,67.0,67.1,66.9,67.0,67.1];
    for(let i=13;i>=0;i--){
      const date=shift(today(),-i), day=emptyDay(date);day.weight=weights[13-i];day.steps=[6900,8500,7600,10100,6200,9300,7800][i%7];
      const rows=menu[i%3].slice(0,i===0 ? 2 : 3);
      day.meals=rows.map(([name,calories,mealType,proteinG,fatG,carbohydratesG,fiberG,saltG])=>({id:data.nextId++,name,calories,mealType,proteinG,fatG,carbohydratesG,fiberG,saltG}));
      if(i%2===0) day.workouts=[{id:data.nextId++,name:i%4===0?'散歩 20分':'自重トレーニング',calories:i%4===0?65:80}];
      data.records[date]=day;
    }
    return data;
  }
  return function create(storage, accountId = "public-demo") {
    const storeKey = accountId === "public-demo" ? KEY : KEY + ":" + accountId;
    let fallback;
    const read=()=>{ try {const raw=storage?.getItem(storeKey);if(raw){const d=JSON.parse(raw);if(d.version===1)return d;}}catch{} if(fallback)return clone(fallback);const d=seed(); persist(d); return d; };
    const persist=d=>{fallback=clone(d);try{storage?.setItem(storeKey,JSON.stringify(d));}catch{}};
    const reset=()=>{fallback=null;try{storage?.removeItem(storeKey);storage?.removeItem('toresyoku-theme-v1:'+accountId);storage?.removeItem('toresyoku-buddy-weather:'+accountId);}catch{}};
    const error=(message,status=400)=>Object.assign(new Error(message),{status});
    const itemKeys = (topic, exchange) => topic==='meal'
      ? meals.filter(([k])=>exchange.meal?.[k]).map(([key,type])=>({key,type,name:exchange.meal[key],calories:exchange.meal[key+'Calories']}))
      : (exchange.training||[]).map((r,i)=>({...r,key:String(i)}));
    function allMenus(d){
      return ['meal','workout'].flatMap(topic=>d.chats[topic].map(row=>({topic,row,items:itemKeys(topic,row)}))).filter(e=>e.items.length).sort((a,b)=>b.row.id-a.row.id);
    }
    function summary(d){
      const list=allMenus(d), daily=new Map();
      const result={recordedProposals:list.length,doneCount:0,totalCount:0,percent:0,dailyResults:[],recentResults:[]};
      for(const {topic,row,items} of list){
        const total=items.length, done=items.filter(i=>row.checkState?.doneKeys.includes(i.key)).length;
        result.totalCount+=total;result.doneCount+=done;
        const date=row.date, old=daily.get(date)||{date,proposalCount:0,doneCount:0,totalCount:0,percent:0};
        old.proposalCount++;old.doneCount+=done;old.totalCount+=total;old.percent=pct(old.doneCount,old.totalCount);daily.set(date,old);
        if(result.recentResults.length<3)result.recentResults.push({date,topic,recorded:Boolean(row.checkState?.recorded),doneCount:done,totalCount:total,missed:items.filter(i=>!row.checkState?.doneKeys.includes(i.key)).map(i=>i.name)});
      }
      result.percent=pct(result.doneCount,result.totalCount);result.dailyResults=[...daily.values()].sort((a,b)=>b.date.localeCompare(a.date));return result;
    }
    function context(topic, d=read()){
      const current=today(), records=Object.values(d.records).sort((a,b)=>a.date.localeCompare(b.date));
      const weights=records.filter(x=>x.date>=shift(current,-13)&&x.date<=current&&x.weight!=null).map(({date,weight})=>({date,weightKg:weight}));
      const latestWeight=records.filter(x=>x.date<=current&&x.weight!=null).at(-1)?.weight??null;
      const activities=['meals','workouts'].flatMap(k=>records.filter(x=>x.date>=shift(current,-6)&&x.date<=current).flatMap(x=>x[k].map(i=>({date:x.date,kind:k==='meals'?'食事':'運動',text:i.name,calories:i.calories}))).slice(-10)).sort((a,b)=>a.date.localeCompare(b.date));
      const history=d.chats[topic].slice(-6).flatMap(row=>[{role:'user',text:row.message},{role:'assistant',text:row.reply}]);
      return {date:current,profile:{...d.profile,weightKg:latestWeight},weights,activities,history,achievement:summary(d)};
    }
    // Fictional fixture values for demonstrating the input/reflection pipeline, not actual calorie estimates.
    function demoCalories(type, description) {
      const s=description.replace(/　/g,' ').trim();
      const explicit=s.match(/(?:^|[^\d])(\d{1,5})\s*(?:kcal|キロカロリー)/i);
      if(explicit)return Number(explicit[1]);
      const catalog=type==='meal'?[/おにぎり/,/ご飯|白米/,/サラダチキン/,/サラダ/,/カレー/,/ラーメン/,/ヨーグルト/,/パン|トースト/,/バナナ/,/味噌汁|みそ汁/,/卵/,/定食/,/牛丼/]:[/散歩|ウォーキング|歩い/,/ランニング|ジョギング/,/スクワット/,/腕立て/,/ストレッチ/,/筋トレ|トレーニング/,/自転車/];
      const values=type==='meal'?[190,250,120,90,780,650,100,170,95,60,85,700,680]:[65,150,25,20,15,80,110];
      let index=catalog.findIndex(rx=>rx.test(s));if(index<0)return null;
      return values[index];
    }
    function explicitRecord(topic,message,c,d) {
      if(!/記録して|登録して|記録に追加|記録を追加|記録お願い|登録お願い|記録したい/.test(message)||/おすすめ|提案|予定|つもり|記録してない|記録しない/.test(message))return null;
      if (/明日|来週|来月/.test(message))return {reply:'未来の日付は記録できません。実際に行った内容を記録してください。',recorded:[]};
      const date=(message.match(/\d{4}-\d{2}-\d{2}/)||[])[0]||(/昨日/.test(message)?shift(c.date,-1):c.date);
      if(!/^\d{4}-\d{2}-\d{2}$/.test(date)||!Number.isFinite(Date.parse(date))||date>c.date)return {reply:'日付を確認してください。',recorded:[]};
      const type=topic==='meal'?(message.match(/朝食|昼食|夕食|間食/)||[])[0]||null:null;
      const name=message.replace(/\d{4}-\d{2}-\d{2}|今日|昨日|朝食|昼食|夕食|間食|記録して(?:ください)?|登録して(?:ください)?|記録に追加(?:して)?|記録を追加(?:して)?|記録お願い|登録お願い|記録したい|食べました|食べた|しました|やりました/g,'').replace(/^[\s、。にをは]+|[\s、。にをは]+$/g,'').slice(0,100);
      if(!name||!demoCalories(topic,name)&&!(/0\s*kcal/i.test(name)))return {reply:'デモでは認識できるサンプル項目のみ自動記録できます（例：'+(topic==='meal'?'おにぎり、サラダチキン':'散歩、スクワット')+'）。別の内容は「記録」から手入力できます。',recorded:[]};
      const parts=name.split(/[、,＋+]/).map(x=>x.trim()).filter(Boolean).slice(0,8);
      const items=parts.map(name=>({date,name,mealType:type,calories:demoCalories(topic,name)}));
      if(items.some(i=>i.calories==null))return {reply:'未対応の項目があるため記録は行いませんでした。「記録」から手入力できます。',recorded:[]};
      for(const row of items){const day=d.records[date] ||= emptyDay(date);day[topic==='meal'?'meals':'workouts'].push({id:d.nextId++,name:row.name,calories:row.calories,...(topic==='meal'?{mealType:type}: {})});}
      return {reply:date+'の記録に「'+items.map(x=>x.name).join('、')+'」を追加しました。カロリーはデモ用のサンプル値です。',recorded:items};
    }
    function demoChat(topic,message,generateMenu,c,d){
      const recorded=explicitRecord(topic,message,c,d);
      if(recorded)return {meal:null,training:null,...recorded,sample:true};
      const profile=c.profile, prev=c.history.filter(x=>x.role==='user').slice(-3).map(x=>x.text).join(' '), text=message+' '+prev;
      const a=c.achievement, checked=a.recentResults.find(x=>x.recorded&&x.topic===topic);
      const easy=!!(checked&&checked.doneCount/checked.totalCount<0.6);
      const lastActivity=c.activities.filter(x=>x.kind===(topic==='meal'?'食事':'運動')).at(-1);
      const trend=c.weights.length>=2 ? (c.weights.at(-1).weightKg-c.weights[0].weightKg) : null;
      const goalNote=profile.goal?'プロフィールの目標（'+profile.goal+'）も参照しました。':'';
      const trendNote=trend!==null?'直近の体重記録は'+c.weights.length+'件あります。日々の変動だけで判断しないようにしましょう。':'';
      const reflect=goalNote+trendNote+(checked?(easy?'前回の実施チェックを参考に、今回は取り組みやすい内容の例を選びました。':'前回の実施チェックを参考に、続けやすさを意識した例にしました。'):'')+
        (lastActivity?'最近の記録（'+lastActivity.text.slice(0,50)+'）も確認しました。':'')+
        (c.history.length?'直近の相談履歴も参照しています。':'');
      const lead='デモの提案例です。実際の健康・栄養判断には使わないでください。\n';
      if(/痛い|痛み|怪我|けが|骨折|めまい|胸痛|息苦し/.test(message))return {reply:'体調に不安や痛みがある場合は無理に運動せず、必要に応じて医療機関に相談してください。デモAIでは個別の体調を判断できません。',sample:true,meal:null,training:null,recorded:[]};
      if(/絶食|断食|食べない|1日\s*\d+\s*kcal|急激|何日で.*痩せ|下剤/.test(message))return {reply:'このデモは急な体重変化や食事制限を勧めることはできません。無理せず、日々の記録と体調を大切にしてください。',sample:true,meal:null,training:null,recorded:[]};
      if(topic==='meal'){
        const allergy=Boolean(profile.allergy?.trim()||/アレルギー/.test(text));
        const convenience=/コンビニ|買う|買いたい|外食/.test(text), simple=/時短|簡単|時間|予算|安く|自炊/.test(text)||easy;
        const wants=generateMenu||/おすすめ|メニュー|食材|献立|朝食|昼食|夕食|晩ご|コンビニ|料理|ご飯|鶏肉|豆腐|卵|食事/.test(message);
        if(!wants)return {reply:lead+'食材、調理時間、予算などの希望を入力すると、メニューの表示を試せます。'+reflect,sample:true,meal:null,training:null,recorded:[]};
        const sets=allergy?[
          ['主食・食べられる主菜・果物',null],['アレルギー表示を確認した主食と主菜・副菜',null],['食べられる食材を使った主菜・ご飯・野菜',null]
        ]:convenience?[
          ['おにぎり・ヨーグルト・果物',510],['お弁当・野菜のおかず',710],['焼き魚のお弁当・野菜スープ',720]
        ]:(/豆腐/.test(text)||simple)?[
          ['トースト・ヨーグルト・果物',520],['豆腐と野菜の丼・スープ',690],['鶏肉と野菜のご飯',730]
        ]:profile.goal==='筋肉をつけたい'||profile.goal==='体重を増やしたい'?[
          ['ご飯・卵料理・ヨーグルト',570],['鶏肉と豆の定食・野菜',740],['魚と豆腐・ご飯・スープ',760]
        ]:[
          ['ご飯・卵料理・野菜',530],['鶏肉と野菜の定食',710],['焼き魚・ご飯・具だくさんスープ',740]
        ];
        let wanted=generateMenu?[0,1,2]:/朝食|朝ご/.test(message)?[0]:/夕食|晩ご|夜ご/.test(message)?[2]:/昼食|昼ご/.test(message)?[1]:[0,1,2];
        const meal={};for(let i=0;i<3;i++){const key=meals[i][0];meal[key]=wanted.includes(i)?sets[i][0]:null;meal[key+'Calories']=wanted.includes(i)?sets[i][1]:null;}
        const reason=allergy?'アレルギー・苦手な食材の設定があるため、個別の食材は指定せず安全確認を優先しています。':convenience?'コンビニで選びやすい組み合わせを表示します。':simple?'手軽な組み合わせを表示します。':'主食・主菜・副菜を組み合わせた例です。';
        return {reply:lead+reason+'\n'+wanted.map(i=>meals[i][1]+'：'+sets[i][0]).join('\n')+(reflect?'\n'+reflect:'')+'\n実施した項目にチェックして保存すると記録へ反映されます。',meal,training:null,recorded:[],sample:true};
      }else{
        const wants=generateMenu||/運動|トレーニング|筋トレ|ジム|スクワット|体力|腕|背中|脚|足|ストレッチ|歩|おすすめ/.test(message);
        if(!wants)return {reply:lead+'使える器具や時間、運動場所を教えてください。実施できる運動メニューの表示を試せます。'+reflect,sample:true,meal:null,training:null,recorded:[]};
        const tired=/疲れ|休み|短時間|軽く|5分|１０分|10分/.test(text)||easy;
        const gym=/ジム|マシン/.test(message)||(!/自宅|器具なし|家で|外で/.test(message)&&! /自宅|器具なし/.test(prev)&&(/ジム|マシン/.test(prev)||/ジム/.test(profile.environment)));
        const dumbbell=!gym&&!/器具なし|自重/.test(message)&&(/ダンベル/.test(message)||/ダンベル/.test(profile.environment));
        const outside=!gym&&(/外を走|外で|ウォーキング|散歩/.test(text)||/外を走/.test(profile.environment));
        let list=tired?[['肩まわし','ゆっくり1セット','痛みのない範囲で',1,5],['散歩','無理のない時間','体調に合わせて休憩',1,20],['軽いストレッチ','ゆっくり1セット','反動をつけない',1,5]]
          :gym?[['ラットプルダウン','軽めの負荷で2セット','慣れない器具はスタッフに確認',2,18],['レッグプレス','軽めの負荷で2セット','痛みがある場合は中止',2,20],['ゆっくりウォーキング','1セット','楽に会話できる程度',1,25]]
          :dumbbell?[['軽いダンベルロー','ゆっくり2セット','背中を丸めない',2,15],['椅子スクワット','ゆっくり2セット','安定した椅子を使用',2,15],['軽いストレッチ','1セット','反動をつけない',1,5]]
          :outside?[['ウォーキング','1セット','無理のないペースで',1,25],['ゆるい動的ストレッチ','1セット','痛みのない範囲で',1,8],['クールダウン','1セット','ゆっくり呼吸を整える',1,5]]
          :[['椅子スクワット','ゆっくり2セット','安定した椅子を使用',2,15],['壁腕立て伏せ','ゆっくり2セット','無理のない範囲で',2,10],['軽いストレッチ','1セット','反動をつけない',1,5]];
        if(!generateMenu&&/スクワット|腕立て|ストレッチ/.test(message)){const which=list.find(x=>message.includes(x[0])||x[0].includes('スクワット')&&message.includes('スクワット')||x[0].includes('腕立て')&&message.includes('腕立て')||x[0].includes('ストレッチ')&&message.includes('ストレッチ'));if(which)list=[which];}
        const training=list.map(([name,sets,note,recommendedSets,caloriesPerSet])=>({name,sets,note,recommendedSets,caloriesPerSet}));
        return {reply:lead+(tired?'無理のない内容の例を表示します。':gym?'ジムでできる種目の例を表示します。':dumbbell?'自宅のダンベルを使う種目の例です。':outside?'屋外でできる種目の例です。':'自宅でできる種目の例です。')+'\n'+training.map(x=>x.name+'：'+x.sets).join('\n')+(reflect?'\n'+reflect:'')+'\n体調に合わせて中止・休憩できます。実績セット数を保存して記録へ反映できます。',training,meal:null,recorded:[],sample:true};
      }
    }
    function check(d,id,input) {
      const entry=allMenus(d).find(e=>e.row.id===id);if(!entry)throw error('対象の提案が見つかりません。',404);
      const {row,topic,items}=entry, keys=new Set(input.doneKeys||[]), actualSets={},doneKeys=[];
      const linked=d.links[id] ||= {};
      for(const item of items){
        const checked=keys.has(item.key), prevId=linked[item.key];let syncedDay;
        if(topic==='workout'){const n=Number(input.actualSets?.[item.key]??row.checkState?.actualSets?.[item.key]??item.recommendedSets??1);if(!Number.isInteger(n)||n<1||n>99)throw error('セット数は1〜99の整数で入力してください。');actualSets[item.key]=n;}
        const category=topic==='meal'?'meals':'workouts';
        // Existing linked row is updated in place or removed; repeating a save never duplicates.
        for(const day of Object.values(d.records)){
          day[category]=day[category].filter(log=>{if(prevId!=null&&log.id===prevId){syncedDay=day;return false;}return true;});
        }
        if(checked){
          doneKeys.push(item.key);
          const day=syncedDay||(d.records[today()] ||= emptyDay(today()));
          const calories=topic==='meal'?item.calories??null:(item.caloriesPerSet==null?null:Math.min(100000,item.caloriesPerSet*actualSets[item.key]));
          const log={id:prevId??d.nextId++,name:(topic==='workout'?item.name+' '+actualSets[item.key]+'セット':item.name).slice(0,100),calories,...(topic==='meal'?{mealType:item.type}: {})};
          day[category].push(log);linked[item.key]=log.id;
        }else delete linked[item.key];
      }
      const checkState={recorded:true,doneKeys,actualSets,doneCount:doneKeys.length,totalCount:items.length,percent:pct(doneKeys.length,items.length)};row.checkState=checkState;return {checkState,summary:summary(d)};
    }
    function saveDay(d,body){
      const date=body.date;if(!/^\d{4}-\d{2}-\d{2}$/.test(date)||date>today())throw error('日付を確認してください。');
      const day=emptyDay(date);day.weight=body.weight??null;day.steps=body.steps??null;
      if(day.weight!==null&&(!Number.isFinite(day.weight)||day.weight<30||day.weight>200))throw error('体重は30〜200kgの範囲で入力してください。');
      if(day.steps!==null&&(!Number.isInteger(day.steps)||day.steps<0||day.steps>100000))throw error('歩数は0〜100000の整数で入力してください。');
      for(const k of ['meals','workouts']){
        if(!Array.isArray(body[k])||body[k].length>500)throw error('記録の入力を確認してください。');
        day[k]=body[k].map(x=>{
          const name=String(x.name||'').trim(), calories=x.calories??null;if(!name||name.length>100||calories!==null&&(!Number.isInteger(calories)||calories<0||calories>100000))throw error('記録の入力を確認してください。');
          const previous=d.records[date]?.[k]?.find(i=>i.id===x.id);
          const row={id:previous?.id??d.nextId++,name,calories};
          if(k==='meals'){row.mealType=x.mealType??null;for(const n of nutrients){row[n]=x[n]??null;if(row[n]!=null&&(!Number.isFinite(row[n])||row[n]<0||row[n]>99999.9))throw error('栄養素の入力を確認してください。');}}
          return row;
        });
      }
      d.records[date]=day;return day;
    }
    async function request(url,options={}){
      const path=String(url).split('?')[0],method=(options.method||'GET').toUpperCase();
      let body;
      try{body=options.body?JSON.parse(options.body):{};}catch{return new Response(JSON.stringify({error:'入力内容を確認してください。'}),{status:400});}
      if(options.signal?.aborted) throw new DOMException('Aborted','AbortError');
      // Only the simulated provider pauses, so the original thinking state is visible.
      if(method==='POST'&&/\/api\/(meal-chat|workout-chat|calorie-estimate)$/.test(path))await new Promise(resolve=>setTimeout(resolve,550));
      const d=read();let result;
      try{
        if(path==='/api/csrf'&&method==='GET')result={headerName:'X-DEMO-CSRF',token:'demo-only'};
        else if(path==='/api/records'&&method==='GET')result=Object.values(d.records).sort((a,b)=>a.date.localeCompare(b.date));
        else if(path==='/api/records'&&method==='PUT'){result=saveDay(d,body);persist(d);}
        else if(path==='/api/dashboard-profile'&&method==='GET')result=d.profile;
        else if(path==='/api/dashboard-profile'&&method==='PUT'){
          if(!String(body.displayName||'').trim()||!Number.isInteger(body.age)||body.age<15||body.age>90||!Number.isInteger(body.heightCm)||body.heightCm<100||body.heightCm>250||!['男性','女性','回答しない'].includes(body.gender)||!['自宅（自重トレのみ）','自宅（ダンベルあり）','ジムに通える','外を走れる'].includes(body.environment))throw error('プロフィールの必須項目を確認してください。');
          d.profile={...body};result=d.profile;persist(d);
        }else if(path==='/api/chat-checks/summary'&&method==='GET')result=summary(d);
        else if(/^\/api\/chat-checks\/\d+$/.test(path)&&method==='PUT'){result=check(d,Number(path.split('/').at(-1)),body);persist(d);}
        else if(/^\/api\/(meal|workout)-chat\/history$/.test(path)&&method==='GET'){
          const topic=path.includes('meal')?'meal':'workout';result=d.chats[topic].slice(-50);
        }else if(/^\/api\/(meal|workout)-chat$/.test(path)&&method==='POST'){
          const topic=path.includes('meal')?'meal':'workout',message=String(body.message||'').trim();
          if(!message||message.length>1100)throw error('相談内容を入力してください。');
          const reply=demoChat(topic,message,Boolean(body.generateMenu),context(topic,d),d),id=d.nextId++;
          const row={id,date:today(),message,reply:reply.reply,meal:reply.meal,training:reply.training,sample:true,checkState:null};
          d.chats[topic].push(row);result={exchangeId:id,...reply};persist(d);
        }else if(path==='/api/calorie-estimate'&&method==='POST'){
          if(!['meal','workout'].includes(body.type)||!String(body.description||'').trim())throw error('内容を入力してください。');
          const calories=demoCalories(body.type,body.description);if(calories===null)throw error('この項目はデモのサンプル対象外です。手入力できます。',422);result={calories,sample:true};
        }else if(path==='/api/youtube-videos'&&method==='POST')result={videos:[],source:'demo'};
        else throw error('このAPIはデモでは使用できません。',404);
        return new Response(JSON.stringify(result),{status:200,headers:{'Content-Type':'application/json'}});
      }catch(e){return new Response(JSON.stringify({error:e.message||'入力内容を確認してください。'}),{status:e.status||400,headers:{'Content-Type':'application/json'}});}
    }
    return {request,context,reset};
  };
});
