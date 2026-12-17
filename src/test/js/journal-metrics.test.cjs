const {test}=require('node:test');
const assert=require('node:assert/strict');
const metrics=require('../../main/resources/static/js/dashboard/metrics.js');

test('Japan clock selects the meal at every boundary, including midnight',()=>{
 for(const [time,expected] of [['04:59','夕食'],['05:00','朝食'],['10:59','朝食'],['11:00','昼食'],['14:59','昼食'],['15:00','間食'],['17:59','間食'],['18:00','夕食'],['23:59','夕食'],['00:00','夕食']]){
  assert.equal(metrics.mealPeriod(new Date(`2026-10-25T${time}:00+09:00`)),expected,time);
 }
 assert.deepEqual(metrics.clock(new Date('2026-10-24T15:00:00Z')),{date:'2026-10-25',hour:0});
});
test('calendar weeks use Monday through Sunday and exclude future dates',()=>{
 const week=metrics.windowFor('2026-10-21','week','2026-10-21');
 assert.equal(week.start,'2026-10-19');assert.equal(week.end,'2026-10-25');assert.equal(week.dates.length,3);
 assert.equal(metrics.windowFor('2026-10-25','week','2026-10-25').dates.length,7);
 const crossing=metrics.windowFor('2027-01-01','week','2027-01-01');
 assert.equal(crossing.start,'2026-12-28');assert.equal(crossing.end,'2027-01-03');
});
test('monthly ranges include leap days and clamp navigation at month ends',()=>{
 assert.equal(metrics.windowFor('2024-02-15','month','2024-03-01').dates.length,29);
 assert.equal(metrics.windowFor('2026-02-15','month','2026-03-01').dates.length,28);
 assert.equal(metrics.windowFor('2026-10-25','month','2026-10-25').dates.length,25);
 assert.equal(metrics.move('2024-01-31','month',1),'2024-02-29');
 assert.equal(metrics.move('2026-03-31','month',-1),'2026-02-28');
 assert.equal(metrics.move('2026-12-31','month',1),'2027-01-31');
});
test('averages count days with values, ignore missing values and retain entered zero',()=>{
 const records={
  '2026-10-19':{meals:[{calories:400,proteinG:20},{calories:200,proteinG:null}],workouts:[{calories:100}]},
  '2026-10-20':{meals:[{calories:null,proteinG:10,fatG:0}],workouts:[]},
  '2026-10-21':{meals:[{calories:0,proteinG:'',fatG:null}],workouts:[{calories:null}]},
  '2026-10-22':{meals:[{calories:9999,proteinG:9999}],workouts:[]}
 };
 const stats=metrics.aggregate(records,metrics.windowFor('2026-10-21','week','2026-10-21'));
 assert.deepEqual(stats.metrics.cal,{total:600,average:300,days:2});
 assert.deepEqual(stats.metrics.p,{total:30,average:15,days:2});
 assert.deepEqual(stats.metrics.f,{total:0,average:0,days:1});
 assert.deepEqual(stats.metrics.burn,{total:100,average:100,days:1});
 assert.deepEqual(stats.metrics.fiber,{total:null,average:null,days:0});
 assert.equal(stats.mealDays,3);assert.equal(stats.daily[1].cal,null);
 records['2026-10-19'].meals.pop();
 assert.equal(metrics.aggregate(records,stats).metrics.cal.total,400);
});
test('an empty range has no fabricated calories or nutrient averages',()=>{
 const stats=metrics.aggregate({},metrics.windowFor('2026-10-25','month','2026-10-25'));
 assert.equal(stats.mealDays,0);assert.equal(stats.metrics.cal.total,null);assert.equal(stats.metrics.p.average,null);
});

test('the calorie circle separates calories within the target from only the excess',()=>{
 const below=metrics.calorieSegments(1280,2000);
 assert.equal(below.withinRatio,.64);assert.equal(below.excessRatio,0);assert.equal(below.remainingRatio,.36);
 const exact=metrics.calorieSegments(2000,2000);
 assert.equal(exact.withinRatio,1);assert.equal(exact.excessRatio,0);
 const over=metrics.calorieSegments(2280,2000);
 assert.equal(over.withinCalories,2000);assert.equal(over.excessCalories,280);
 assert.ok(Math.abs(over.withinRatio-2000/2280)<1e-12);
 assert.ok(Math.abs(over.excessRatio-280/2280)<1e-12);
 assert.ok(Math.abs(over.withinRatio+over.excessRatio-1)<1e-12);
 const triple=metrics.calorieSegments(6000,2000);
 assert.equal(triple.withinRatio,1/3);assert.equal(triple.excessRatio,2/3);
 for(const goal of [null,0,undefined,NaN]){const s=metrics.calorieSegments(2280,goal);assert.equal(s.hasGoal,false);assert.equal(s.excessRatio,0)}
});

