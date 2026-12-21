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
  t+=61000;await feed({},res);assert.equal(calls,2);assert.equal(res.code,503);
  await eventFeed('')({},res);assert.equal(res.value.error,'not_configured');
});
