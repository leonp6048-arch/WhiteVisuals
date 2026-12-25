const test = require('node:test');
const assert = require('node:assert/strict');
const {eventFeed} = require('../src/funtime');
test('FunTime coalesces requests, filters fields and expires stale data',async()=>{
  let t=1000, calls=0;
  const feed=eventFeed('fixture',async()=>{
    if (++calls>1) return new Response(null,{status:429,headers:{'retry-after':'120'}});
    return Response.json({data:{anarchy1001:[{name:'Вулкан',phase:'ACTIVE',timeLeftSeconds:60,coordinates:{x:-2,y:60,z:12},private:'ignored'}]}});
  },()=>t);
  const res={set(){},status(n){this.code=n;return this},json(obj){this.value=obj}};
  await Promise.all([feed({},res),feed({},res)]);
  assert.equal(calls,1);
  assert.deepEqual(res.value.events[0],{server:'1001',name:'Вулкан',type:'',loot:'',phase:'ACTIVE',seconds:60,xyz:[-2,60,12]});
  t+=31000;await feed({},res);assert.equal(res.value.ageMs,31000);
  t+=61000;await feed({},res);assert.equal(calls,2);assert.equal(res.code,200); // Störung: letzter Stand bis 5 Minuten, ageMs sagt wie alt
  t+=210000;await feed({},res);assert.equal(res.code,503);
  await eventFeed('')({},res);assert.equal(res.value.error,'not_configured');
});

test('FunTime items format: anarchy ids, phases, loot, coordinates, next scheduled event',async()=>{
  const feed=eventFeed('fixture',async()=>Response.json({items:[
    {server:'anarchy1001',nextScheduledEventInSeconds:2274,events:[]},
    {server:'anarchy101',nextScheduledEventInSeconds:474,events:[
      {type:'ALTAR_UNDEAD',name:'Алтарь нежити',origin:'CALLED',phase:'LOOTING',timeLeftSeconds:510,loot:{code:'ELITE',name:'Элитный'},location:{x:-360,y:72,z:519}},
      {type:'MYSTIC_BEACON',name:'Загадочный маяк',phase:'ACTIVATING',timeLeftSeconds:1,location:{x:1325.7,y:100,z:-81}}]}]}),()=>0);
  const res={set(){},status(n){this.code=n;return this},json(obj){this.value=obj}};
  await feed({},res);
  assert.equal(res.code,200);
  assert.deepEqual(res.value.events,[
    {server:'1001',name:'',type:'SOON',phase:'',loot:'',seconds:2274,xyz:null},
    {server:'101',name:'',type:'SOON',phase:'',loot:'',seconds:474,xyz:null},
    {server:'101',name:'Алтарь нежити',type:'ALTAR_UNDEAD',phase:'LOOTING',loot:'ELITE',seconds:510,xyz:[-360,72,519]},
    {server:'101',name:'Загадочный маяк',type:'MYSTIC_BEACON',phase:'ACTIVATING',loot:'',seconds:1,xyz:[1325,100,-81]}]);
});
