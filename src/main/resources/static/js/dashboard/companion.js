/** Match an explicit barbell bench press entry, with optional rep and set counts. */
(function () {
    'use strict';
    function loadKg(name) {
        const title = (name || '').normalize('NFKC').trim();
        // The suffix check excludes targets, failed attempts and ambiguous weight ranges.
        const value = title.match(/^(?:バーベル\s*)?ベンチプレス\s*:?\s*(\d+(?:\.\d+)?)\s*(?:kg|キロ(?:グラム)?)(?:\s*[×x*]?\s*\d+\s*(?:回|セット)?){0,2}\s*$/i);
        return value && Number.isFinite(Number(value[1])) ? Number(value[1]) : 0;
    }
    function benchMax(records) {
        let best = 0;
        for (const day of Object.values(records)) {
            for (const row of day.workouts || []) best = Math.max(best, loadKg(row.name));
        }
        return best;
    }
    function fullMeals(day) {
        const types = new Set((day?.meals || []).map(row => row.mealType));
        return ['朝食','昼食','夕食'].every(type => types.has(type));
    }
    function achievement(before, after, dates) {
        const best = benchMax(after), old = benchMax(before);
        if (best > old) return {pose:'press', text:old ? 'ベンチプレス、'+best+' kg！ '+old+' kg を超えたね。自己ベスト更新！' : 'ベンチプレス '+best+' kg！ 最初の重量、覚えたよ。'};
        for (const date of dates) {
            if (!fullMeals(before[date]) && fullMeals(after[date])) return {pose:'wave', text:'朝・昼・夜の記録がそろったね！ 一日分、振り返れるよ。'};
        }
        return null;
    }
    if (typeof module !== 'undefined' && module.exports) { module.exports={loadKg,achievement}; return; }
    const root=document.getElementById('gym-buddy');
    if (!root) return;
    const scene=document.querySelector('.street-sky');
    const path=document.querySelector('.park-scenery');
    const entrance=document.querySelector('.gym-entrance');
    const sill=document.querySelector('.gym-sill');
    const anchor=root.querySelector('.buddy-position'), actor=root.querySelector('button');
    const canvas=actor.querySelector('canvas'), ctx=canvas.getContext('2d');
    const artWidth=canvas.width/2, artHeight=canvas.height/2;
    const artOverhang=parseFloat(getComputedStyle(canvas).getPropertyValue('--buddy-art-overhang'))||0;
    const pathInset=12;
    const footOrigin=artHeight-artOverhang-pathInset;
    const balloon=root.querySelector('.buddy-balloon'), line=root.querySelector('.buddy-line');
    const announcement=root.querySelector('.buddy-announcement');
    const storageKey='toresyoku-buddy-weather:'+window.dashboardConfig.accountId;
    let mode='auto', weatherNote='', requestVersion=0;
    try { const saved=localStorage.getItem(storageKey); if(['auto','dry','rain'].includes(saved)) mode=saved; } catch {}
    let x=window.innerWidth*.24, direction=1, stride=0, clock=0, previousTime=0, landscapeTravel=0;
    const walkingSpeed=48;
    const stance=0.58, outdoorStepSpan=18;
    let pose='walk', speechEnd=0, lastReport=null, frozen=false;
    const reduced=matchMedia('(prefers-reduced-motion: reduce)');
    const commentInterval=25000;
    const recentComments=[];
    let commentTimer;
    let exercise=null, previousExerciseFrame=null, queuedExercise=null, reportSpeaking=false;
    const exerciseAnnouncements={
        'monkey-bars':'棒人間くんが雲梯を渡り、後ろに一回転して着地します。',
        pullup:'棒人間くんが取っ手で懸垂します。',
        curls:'棒人間くんが間食の文字でダンベルをします。'
    };
    const exerciseOrder=Object.keys(exerciseAnnouncements);
    let nextExerciseAt=12, nextExerciseIndex=0;

    function inputOpen() {
        return document.querySelector('dialog[open]') ||
            document.activeElement?.matches('input, textarea, select, [contenteditable="true"]');
    }
    function grounds() {
        const doorway=entrance.getBoundingClientRect();
        const wall=sill.getBoundingClientRect();
        return {
            sidewalk:root.getBoundingClientRect().bottom-pathInset,
            floor:doorway.bottom-3,
            doorX:doorway.left+doorway.width/2,
            left:wall.left,
            right:wall.right
        };
    }
    function endExercise() {
        if (!exercise) return;
        exercise.end();
        exercise=null;
        previousExerciseFrame=null;
        entrance.classList.remove('is-open');
        delete root.dataset.exercise;
        actor.removeAttribute('tabindex');
        announcement.textContent='';
        anchor.style.transform='translateX('+x+'px)';
    }
    function startExercise(kind, manual=false) {
        if (document.hidden || inputOpen()) return false;
        if (!manual && (frozen || reduced.matches || !balloon.hidden || actor.matches(':hover,:focus-visible'))) return false;
        if (manual && reportSpeaking && !balloon.hidden) {
            queuedExercise={kind, panel:document.getElementById('record-kind-content')};
            return false;
        }
        if (exercise?.kind===kind && exercise.target.isConnected) return true;
        const next=window.BuddyExercises.begin(kind, root, x, grounds(), {manual, still:frozen||reduced.matches});
        if (!next) return false;
        endExercise();
        exercise=next;
        pose='walk';
        balloon.hidden=true;
        root.dataset.exercise=kind;
        actor.tabIndex=-1;
        announcement.textContent=manual ? exerciseAnnouncements[kind] : '';
        nextExerciseIndex=(exerciseOrder.indexOf(kind)+1)%exerciseOrder.length;
        nextExerciseAt=clock+32;
        return true;
    }

    function nextComment() {
        const lines=[
            '木が並んでる道、歩くと気持ちいいね。',
            'ジムのそばに、いい散歩道があるんだ。',
            'ちょっと遠回りして、もう少し歩こうかな。',
            '木のそばを通ると、空気がすこし涼しいね。',
            '散歩してると、次にどんな景色が来るか楽しみ。',
            '今日はどんな一日？　ぼくはお散歩中。'
        ];
        if(root.classList.contains('wet')) lines.push('傘に当たる雨の音、ちょっと好き。','水たまりだ。ここは大またで、ひょいっ。');
        if(document.querySelector('.buddy-monkey-bars')) lines.push('あの雲梯、左から真ん中まで行けるよ。');
        if(document.querySelector('[data-page="review"][aria-current="page"]')) lines.push('前の記録を見にきたの？　ぼくも隣で見てるよ。');
        if(document.querySelector('#record-kind-workout[aria-selected="true"]')) lines.push('バーベルを持つ番が来たら呼んでね。');
        const choices=lines.filter(text=>!recentComments.includes(text));
        const comment=choices[Math.floor(Math.random()*choices.length)];
        recentComments.push(comment);
        if(recentComments.length>4) recentComments.shift();
        return comment;
    }
    function scheduleComment(delay=commentInterval) {
        clearTimeout(commentTimer);
        if(document.hidden) return;
        commentTimer=setTimeout(()=>{
            if(frozen || exercise || inputOpen() || !balloon.hidden) {
                scheduleComment(4000);
                return;
            }
            say(nextComment(),'walk');
        },delay);
    }
    function positionBubble() {
        if (balloon.hidden) return;
        const width=balloon.offsetWidth;
        const start=Math.max(8,Math.min(innerWidth-width-8,x-width/2));
        balloon.style.setProperty('--bubble-left',(start-x)+'px');
        balloon.style.setProperty('--tail-left',(x-start-5)+'px');
    }
    function say(message, action='wave', isReport=false, duration=6.8) {
        endExercise();
        reportSpeaking=isReport;
        pose=action; speechEnd=clock+duration;
        line.textContent=message; announcement.textContent=message; balloon.hidden=false;
        positionBubble();
        scheduleComment();
    }
    function report(before,after,dates) {
        const news=achievement(before,after,dates);
        if(news){lastReport=news;say(news.text,news.pose,true);}
    }
    function settings(){
        const opts=[['auto','北九州市の天気に合わせる'],['dry','晴れを試す'],['rain','雨を試す']];
        return '<details class="buddy-settings form-disclosure"><summary>棒人間くん</summary><label class="field"><span>天気の演出</span><select id="buddy-weather">'+opts.map(([k,label])=>'<option value="'+k+'" '+(mode===k?'selected':'')+'>'+label+'</option>').join('')+'</select></label><p class="form-note"><span id="buddy-weather-note">'+weatherNote+'</span>　天気データ提供 <a href="https://open-meteo.com/" target="_blank" rel="noopener">Open-Meteo</a></p><button type="button" id="buddy-motion" class="text-button">'+(frozen?'散歩を再開':'散歩を一時停止')+'</button></details>';
    }
    async function weather() {
        const version=++requestVersion;
        let wet=mode==='rain', note=wet?'雨の演出中です。':'晴れの演出中です。';
        if(mode==='auto'){
            try {
                const response=await fetch('https://api.open-meteo.com/v1/forecast?latitude=33.88&longitude=130.88&current=rain,showers',{signal:AbortSignal.timeout(7000),credentials:'omit',referrerPolicy:'no-referrer'});
                if(!response.ok) throw Error();
                const {current}=await response.json();
                if(!Number.isFinite(current.rain)||!Number.isFinite(current.showers)) throw Error();
                wet=current.rain+current.showers>0;note=wet?'北九州市に雨が降っています。':'北九州市の降雨はありません。';
            } catch { note='天気を取得できなかったため、通常の散歩を表示しています。'; }
        }
        if(version!==requestVersion)return;
        root.classList.toggle('wet',wet);
        document.body.dataset.weather=wet?'rain':'dry';weatherNote=note;
        const output=document.getElementById('buddy-weather-note');if(output)output.textContent=note;
    }
    document.addEventListener('change',event=>{
        if(event.target.id!=='buddy-weather')return;
        mode=event.target.value;
        try{localStorage.setItem(storageKey,mode)}catch{}
        weather();
    });
    document.addEventListener('click',event=>{
        if(event.target.id==='buddy-motion'){
            frozen=!frozen;
            scene.classList.toggle('paused',frozen);
            event.target.textContent=frozen?'散歩を再開':'散歩を一時停止';
        }
    });
    // Small white pictogram with rounded limbs, drawn in local coordinates from the feet.
    const ink='#34302c', ivory='#fffdf5';
    function stroke(coords,width,color){
        ctx.beginPath();ctx.moveTo(...coords[0]);for(const point of coords.slice(1)) ctx.lineTo(...point);
        ctx.lineWidth=width;ctx.strokeStyle=color;ctx.lineJoin='round';ctx.lineCap='round';ctx.stroke();
    }
    function limb(points,width=4){stroke(points,width+2.6,ink);stroke(points,width,ivory);}
    function head(x,y,r,accent,smile=false){
        ctx.fillStyle=ivory;ctx.beginPath();ctx.arc(x,y,r,0,Math.PI*2);ctx.fill();ctx.strokeStyle=ink;ctx.lineWidth=1.6;ctx.stroke();
        stroke([[x-r+1,y-2],[x+r-1,y-3]],2.3,accent);
        if(smile){
            ctx.beginPath();ctx.arc(x+1,y+1,3,0.12*Math.PI,0.88*Math.PI);
            ctx.lineWidth=1.2;ctx.strokeStyle=ink;ctx.stroke();
        }
    }
    function bench(accent,progress){
        const lift=(1-Math.cos(Math.min(1,progress/2.3)*Math.PI))/2;
        stroke([[-28,-13],[17,-13]],5,ink);stroke([[-24,-12],[-24,-2]],3,ink);stroke([[11,-12],[11,-2]],3,ink);
        head(-22,-22,6,accent);limb([[-13,-19],[7,-19],[18,-14],[24,-3]],4);
        const y=-27-15*lift;
        limb([[-10,-20],[-3-3*lift,-22-9*lift],[-10,y]],3);
        stroke([[-30,y],[9,y]],2.8,ink);
        for(const offset of [-26,-22,3,7])stroke([[offset,y-5],[offset,y+5]],3.4,accent);
    }
    const mix=(from,to,t)=>from+(to-from)*t;
    function walk(t,accent,wet,blend,stepSpan,depth){
        const swing=Math.sin(t*2*Math.PI)*blend;
        const bob=Math.cos(t*4*Math.PI)*1.05*blend;
        const hip=[depth?0:-1,-21+bob];
        const shoulder=[depth?0:1.5,-34+bob];
        function drawLeg(offset) {
            const phase=(t+offset)%1;
            const forward=(phase-stance)/(1-stance);
            // The planted shoe travels backward at the walking pace. The other shoe clears the path.
            const half=stepSpan/2;
            const advance=phase<stance ? mix(half,-half,phase/stance) : mix(-half,half,forward);
            const lift=phase<stance ? 0 : 5.5*Math.sin(forward*Math.PI)*blend;
            const side=offset===0?-1:1;
            const foot=depth ? [side*4,-2+advance*depth*blend-lift] : [mix(side*4,advance,blend),-2-lift];
            const joint=depth ? [side*2,hip[1]] : hip;
            const knee=[mix(joint[0],foot[0],.52)+(depth?side:2),-11+bob*.35+(foot[1]+2)*.4];
            limb([joint,knee,foot],offset===0?3.6:4);
            const toe=depth ? [foot[0]+side*1.9,foot[1]+depth*1.2] : [foot[0]+4,foot[1]];
            stroke([foot,toe],3,accent);
        }
        const backShoulder=depth ? [-3,shoulder[1]] : shoulder;
        const frontShoulder=depth ? [3,shoulder[1]] : shoulder;
        const backHand=depth ? [-8,-24-swing*3+bob] : [-3-swing*7,-23+bob];
        limb([backShoulder,[-4-swing*3,-27+bob],backHand],3);
        drawLeg(0);
        drawLeg(.5);
        limb([shoulder,hip],6);
        head(depth?0:3,-44+bob,7.5,accent);
        if(wet){
            limb([frontShoulder,[8,-27+bob],[12,-32+bob]],3);
            ctx.save();ctx.translate(1,bob);
            stroke([[11,-28],[11,-54]],1.6,ink);
            ctx.beginPath();ctx.moveTo(-7,-53);ctx.quadraticCurveTo(10,-76,30,-53);ctx.quadraticCurveTo(24,-57,20,-52);ctx.quadraticCurveTo(15,-56,11,-52);ctx.quadraticCurveTo(6,-56,2,-52);ctx.quadraticCurveTo(-3,-56,-7,-53);ctx.fillStyle=accent;ctx.fill();ctx.lineWidth=1.4;ctx.strokeStyle=ink;ctx.stroke();
            ctx.restore();
        }else if(pose==='wave'){
            const wave=reduced.matches||frozen?0:Math.sin(clock*12)*2;
            limb([shoulder,[10,-37],[12+wave,-44]],3);
        }else{
            const hand=depth ? [8,-24+swing*3+bob] : [7+swing*7,-24+bob];
            limb([frontShoulder,[5+swing*4,-27+bob],hand],3);
        }
    }
    function stroll(delta) {
        const travel=walkingSpeed*delta;
        const followPoint=innerWidth*(x<innerWidth*0.46 ? 0.39 : 0.64);
        const advance=Math.min(travel*.32,Math.max(0,followPoint-x));
        x+=advance;
        // Once the camera catches up, scenery keeps moving while the walker keeps their place on screen.
        landscapeTravel+=travel-advance;
        path.style.setProperty('--park-distant',-(landscapeTravel*.15%226)+'px');
        path.style.setProperty('--park-verge',-(landscapeTravel*.42%524)+'px');
        path.style.setProperty('--park-rail',-(landscapeTravel*.66%68)+'px');
        path.style.setProperty('--park-path',-(landscapeTravel%118)+'px');
        path.style.setProperty('--park-puddles',-(landscapeTravel%246)+'px');
        if(advance&&!balloon.hidden)positionBubble();
    }
    function climbingElbow(shoulder,dx,dy,distance,front){
        // The bend rotates through depth during a handoff, keeping the wrist
        // on its path and the front elbow clearly ahead of the face.
        const upper=15.8, lower=14.7;
        const along=Math.max(-upper,Math.min(upper,(upper*upper-lower*lower+distance*distance)/(2*distance)));
        const offset=front*Math.sqrt(upper*upper-along*along);
        return [shoulder[0]+(along*dx-offset*dy)/distance,shoulder[1]+(along*dy+offset*dx)/distance];
    }
    function exercisePose(frame,accent) {
        const squat=frame.squat||0, tuck=frame.tuck||0;
        const size=frame.size||1, fold=frame.fold||0;
        const profile=frame.profile||0, lag=frame.lag||0, legStep=frame.legStep||0;
        const pullup=frame.pullup||0;
        ctx.save();
        if(frame.rotation){
            ctx.translate(0,-31*size);
            ctx.rotate(frame.rotation);
            ctx.translate(0,31*size);
        }
        ctx.scale(size,size);
        const shoulders=-34+8*squat+1.4*profile-8*pullup, hips=-21+5*squat-5*pullup;
        const hipX=-4.6*lag*profile, shoulderX=2.4*lag*profile;
        const headX=shoulderX+4.8*profile, headY=shoulders-10;
        const lead=frame.armLead??1, backArm=lead<0?1:0;
        function drawArm([screenX,screenY],index){
            const hand=[screenX/size,screenY/size], side=index===0?-1:1;
            const front=side*lead;
            const shoulder=[
                shoulderX+side*(mix(3,1.8,profile)+pullup)+2.6*Math.max(0,front)*profile,
                shoulders+side*0.85*profile
            ];
            const dx=hand[0]-shoulder[0], dy=hand[1]-shoulder[1], distance=Math.max(0.001,Math.hypot(dx,dy));
            const armLength=mix(15,12.2,pullup);
            const bend=Math.sqrt(Math.max(0,armLength*armLength-distance*distance/4));
            let elbow=frame.elbows?.[index]||[
                (shoulder[0]+hand[0])/2+side*bend*Math.abs(dy)/distance,
                (shoulder[1]+hand[1])/2+bend*Math.abs(dx)/distance
            ];
            if(profile) {
                const bent=climbingElbow(shoulder,dx,dy,distance,front);
                elbow=elbow.map((value,i)=>mix(value,bent[i],profile));
            }
            const depth=profile*(1-front)/2;
            ctx.save();
            ctx.globalAlpha*=1-0.24*depth;
            limb([shoulder,elbow,hand],mix(3.6,3,depth));
            stroke([[hand[0]+(elbow[0]-hand[0])*0.21,hand[1]+(elbow[1]-hand[1])*0.21],hand],3.5,accent);
            ctx.restore();
        }
        if(profile)drawArm(frame.hands[backArm],backArm);
        for (const side of [-1,1]) {
            const hip=[hipX+side*2,hips];
            const shoeX=side*(6-3*tuck+3*squat), shoeY=-2-6*tuck-12*fold;
            const kneeX=side*(5+4*tuck+7*squat), kneeY=-12+3*squat-10*fold-2*pullup;
            const thigh=0.11-0.30*lag+side*0.15*legStep, shin=thigh-0.31-0.16*lag-0.28*tuck;
            const trailKneeX=hip[0]+11*Math.sin(thigh), trailKneeY=hip[1]+11*Math.cos(thigh);
            const knee=[mix(kneeX,trailKneeX,profile),mix(kneeY,trailKneeY,profile)];
            const foot=[mix(shoeX,trailKneeX+9.5*Math.sin(shin),profile),mix(shoeY,trailKneeY+9.5*Math.cos(shin),profile)];
            limb([hip,knee,foot]);
            stroke([foot,[foot[0]+mix(side*3,3.5,profile),foot[1]]],3,accent);
        }
        if(profile){
            limb([[shoulderX+2.9*profile,shoulders-5*profile],[shoulderX,shoulders],[hipX,hips]],6);
            drawArm(frame.hands[1-backArm],1-backArm);
            head(headX,headY,7.5,accent,frame.smile);
            ctx.save();
            ctx.globalAlpha*=profile;ctx.beginPath();ctx.arc(headX+4.2,headY+0.5,0.9,0,2*Math.PI);
            ctx.fillStyle=ink;ctx.fill();ctx.restore();
        }else{
            limb([[shoulderX,shoulders],[hipX,hips]],6);
            head(headX,headY,7.5,accent,frame.smile);
            frame.hands.forEach(drawArm);
        }
        ctx.restore();
    }
    function sparks(x,y,progress,angles,reach,accent){
        const radius=12+reach*progress, length=7+6*(1-progress);
        for (const angle of angles) {
            const dx=Math.cos(angle), dy=Math.sin(angle);
            stroke([[x+radius*dx,y+radius*dy],[x+(radius+length)*dx,y+(radius+length)*dy]],2.3,accent);
        }
    }
    function motionMarks(frame,accent){
        if(!frame.marks) return;
        const p=frame.progress, fade=1-p;
        ctx.save();
        if(frame.marks==='launch'){
            ctx.globalAlpha=0.72*fade;
            for (const side of [-1,1]){
                const x=side*(22+12*p);
                stroke([[x,-30],[x+side*8,8]],2.5,accent);
                stroke([[x+side*14,-14],[x+side*19,11]],1.4,accent);
            }
        }else if(frame.marks==='catch'){
            ctx.globalAlpha=0.94*fade;
            sparks(0,frame.hands[0][1]+3,p,[-3.25,-2.6,-1.95,-1.12,-0.58,0.09],15,accent);
        }else if(frame.marks==='flip'){
            const direction=frame.rotation>0?1:-1;
            ctx.globalAlpha=0.82*Math.sin(Math.PI*p);
            ctx.strokeStyle=accent;ctx.lineCap='round';
            ctx.beginPath();ctx.arc(0,-42,49,frame.rotation-2.5*direction,frame.rotation-0.82*direction,direction<0);ctx.lineWidth=3.6;ctx.stroke();
            ctx.beginPath();ctx.arc(0,-42,59,frame.rotation-2.24*direction,frame.rotation-1.22*direction,direction<0);ctx.lineWidth=1.6;ctx.stroke();
        }else{
            ctx.globalAlpha=0.85*fade;
            sparks(0,-4,p,[-3.1,-2.68,-2.32,-0.82,-0.46,-0.04],53,accent);
            ctx.beginPath();ctx.ellipse(0,-3,24+56*p,4+6*p,0,0,Math.PI*2);
            ctx.lineWidth=1.5;ctx.strokeStyle=accent;ctx.stroke();
        }
        ctx.restore();
    }
    function draw(time){
        const delta=previousTime?(time-previousTime)/1000:0;previousTime=time;
        const walkStep=Math.min(delta,0.2);
        clock+=delta;
        if(!balloon.hidden && clock>=speechEnd){
            pose='walk';balloon.hidden=true;reportSpeaking=false;announcement.textContent='';
            if(queuedExercise?.panel?.isConnected)startExercise(queuedExercise.kind,true);
            queuedExercise=null;
        }
        const moving=!reduced.matches&&!frozen;
        if(!exercise && moving && balloon.hidden && clock>=nextExerciseAt){
            nextExerciseAt=clock+3;
            for(let i=0;i<exerciseOrder.length;i++){
                if(startExercise(exerciseOrder[(nextExerciseIndex+i)%exerciseOrder.length]))break;
            }
        }
        if(exercise && inputOpen())endExercise();
        const ground=exercise ? grounds() : null;
        const frame=exercise?.frame(delta,ground);
        if(exercise && !frame){
            endExercise();
            scheduleComment();
            nextExerciseAt=Math.max(nextExerciseAt,clock+commentInterval/1000+3);
        }
        const strolling=!frame&&moving&&pose==='walk'&&!actor.matches(':hover,:focus-visible')&&!inputOpen();
        const stepSpan=frame?.stepSpan??outdoorStepSpan;
        if(frame?.striding){
            const from=previousExerciseFrame??{x,y:ground.sidewalk};
            stride=(stride+Math.hypot(frame.x-from.x,frame.y-from.y)*stance/stepSpan)%1;
        }else if(strolling){
            stride=(stride+walkStep*walkingSpeed*stance/outdoorStepSpan)%1;
        }
        previousExerciseFrame=frame;
        entrance.classList.toggle('is-open',Boolean(frame?.depth));
        if(frame){
            x=frame.x;
            if(frame.facing)direction=frame.facing;
        }else{
            if(strolling)stroll(walkStep);
            direction=1;
            x=Math.max(37,Math.min(innerWidth-37,x));
        }
        anchor.style.transform='translate3d('+x+'px,'+(frame?frame.y-ground.sidewalk:0)+'px,0)';
        ctx.setTransform(2,0,0,2,0,0);ctx.clearRect(0,0,artWidth,artHeight);ctx.translate(artWidth/2,footOrigin);
        if(!frame || frame.striding || frame.y>=(frame.outside?ground.sidewalk:ground.floor)-2){
            ctx.fillStyle='#37312b23';ctx.beginPath();ctx.ellipse(0,0,pose==='press'?29:11,2,0,0,2*Math.PI);ctx.fill();
        }
        const accent=document.documentElement.style.getPropertyValue('--green')||'#c92228';
        if(frame?.hands){
            motionMarks(frame,accent);
            exercisePose(frame,accent);
        }
        else if(pose==='press')bench(accent,moving?clock-speechEnd+6.8:2.3);
        else {
            ctx.scale(direction,1);
            walk(stride,accent,(!frame||frame.outside)&&root.classList.contains('wet'),
                frame?.strideBlend??Number(strolling),stepSpan,frame?.depth??0);
        }
        requestAnimationFrame(draw);
    }
    root.hidden=false;
    actor.addEventListener('click',()=>say(lastReport?.text||'今日も一緒に歩こう。運動の記録は「ベンチプレス 60kg」みたいに書いてね。',lastReport?.pose||'wave',!!lastReport));
    window.addEventListener('resize',()=>{endExercise();x=Math.max(42,Math.min(innerWidth-42,x));positionBubble();});
    reduced.addEventListener('change',endExercise);
    window.GymBuddy={report,settings,exercise:kind=>startExercise(kind,true)};
    document.addEventListener('visibilitychange',()=>{
        previousTime=0;
        if(document.hidden){endExercise();queuedExercise=null;}
        scheduleComment();
    });
    scheduleComment(4000);
    weather();setInterval(()=>{if(mode==='auto'&&!document.hidden)weather();},1800000);
    requestAnimationFrame(draw);
})();

