import assert from 'node:assert/strict';
import { once } from 'node:events';
import { test } from 'node:test';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { createGateway } from './server.mjs';

const uuid = '0473ad8d-1323-4414-aa15-90b730657a17';
const fields = {stall:'档口号',product:'商品信息',quantity:'数量',price:'单价',kind:'拿/退'};
const row = (id, override={}) => ({record_id:id,fields:{'档口号':'20328.1','商品信息':'62816米色XL','数量':2,'单价':80,'拿/退':'退货',...override}});
async function fixture(t, flags={}) {
  const directory = mkdtempSync(join(tmpdir(),'market-gateway-'));
  const config={appId:'cli_test',appSecret:'test-secret',accessToken:'integration-token-24-characters',
    table:{appToken:'base',tableId:'table',viewId:'view',fields},journalPath:join(directory,'journal.json')};
  const calls=[]; const rows=[row('recA',{'拿/退':'拿货'}),row('recB')];
  const mock=async(url,request)=>{
    const u=new URL(url);calls.push([request.method,u.pathname]);
    if(u.pathname.includes('tenant_access_token'))return Response.json({code:0,tenant_access_token:'tenant',expire:7200});
    assert.equal(request.headers.Authorization,'Bearer tenant');
    if(u.pathname.includes('/wiki/')) return Response.json({code:0,data:{node:{obj_type:'bitable',obj_token:'newBase',title:'另一张清单'}}});
    if(u.pathname.endsWith('/fields'))return Response.json({code:0,data:{items:Object.entries(fields).map(([key,field_name])=>({field_name,type:key==='kind'?3:['stall','product'].includes(key)?1:2}))}});
    if(u.pathname.includes('/views/'))return Response.json({code:0,data:{view:{view_id:u.pathname.split('/').at(-1)}}});
    if(request.method==='GET'){
      if(flags.failRead)throw new Error('offline');
      if(u.pathname.includes('/tblOther/')) return Response.json({code:0,data:{items:[row('recOther',{'档口号':'11031'})],has_more:false}});
      assert.equal(u.searchParams.get('view_id'),'view');
      const second=u.searchParams.has('page_token');
      return Response.json({code:0,data:second?{items:rows.slice(1),has_more:false}:{items:rows.slice(0,1),has_more:true,page_token:'next'}});
    }
    assert.equal(request.method,'POST');assert.equal(u.searchParams.get('client_token'),uuid);
    if(flags.rejectCreate)return Response.json({code:1254302,msg:'Permission denied'});
    const f=JSON.parse(request.body).fields;
    assert.deepEqual(Object.keys(f).sort(),Object.values(fields).sort());
    assert.equal(f['单价'],80);assert.equal(f['数量'],2);assert.equal(f['拿/退'],'退货');
    rows.push({record_id:'recCreated',fields:f});
    if(flags.loseResponse)throw new Error('response lost');
    if(flags.serverErrorAfterWrite)return Response.json({code:1255001,msg:'Internal error'});
    if(flags.failAfterWrite)flags.failRead=true;
    return Response.json({code:0,data:{record:rows.at(-1)}});
  };
  const servers=[];
  async function start(){const server=createGateway(config,mock);servers.push(server);server.listen(0,'127.0.0.1');await once(server,'listening');return `http://127.0.0.1:${server.address().port}/api/sync`;}
  let address=await start();
  t.after(async()=>{for(const server of servers)await new Promise(resolve=>server.close(resolve));rmSync(directory,{recursive:true,force:true});});
  return {rows,calls,config,flags,restart:async()=>{address=await start();},sync:async(payload={},token=config.accessToken,path='/api/sync')=>{
    const response=await fetch(address.replace('/api/sync',path),{method:'POST',headers:{Authorization:`Bearer ${token}`,'Content-Type':'application/json'},body:JSON.stringify(payload)});
    return {status:response.status,...await response.json()};
  }};
}
const draft={id:uuid,stall:'20328.1',product:'62816米色XL',quantity:2,priceCents:8000};
test('reads selected view across pages, preserves text suffix and performs no writes on pull',async t=>{
  const f=await fixture(t);assert.equal((await f.sync({},'wrong')).status,401);
  const result=await f.sync();assert.equal(result.ok,true);assert.equal(result.records.length,2);
  assert.equal(result.records[0].stall,'20328.1');assert.equal(result.records[0].priceCents,8000);
  assert.equal(result.records[0].quantity,2);assert.equal(result.records[1].type,'return');
  assert.equal(f.calls.filter(([method,path])=>method==='POST'&&path.endsWith('/records')).length,0);
});
test('writes exactly five columns and retries safely after gateway restart',async t=>{
  const f=await fixture(t);const first=await f.sync({returns:[draft]});assert.equal(first.created[uuid].id,'recCreated');
  await f.restart();const retry=await f.sync({returns:[draft]});assert.equal(retry.created[uuid].id,'recCreated');
  assert.equal(f.rows.length,3);
  assert.equal((await f.sync({returns:[{...draft,quantity:3}]})).failed.length,1);
});
test('unknown write result survives restart and never blindly creates a second record',async t=>{
  const f=await fixture(t,{loseResponse:true});assert.equal((await f.sync({returns:[draft]})).failed.length,1);
  await f.restart();const retry=await f.sync({returns:[draft]});assert.equal(retry.failed.length,1);assert.equal(f.rows.length,3);
});
test('successful write receipt remains available when subsequent pull fails',async t=>{
  const f=await fixture(t,{failAfterWrite:true});const result=await f.sync({returns:[draft]});
  assert.equal(result.ok,false);assert.equal(result.created[uuid].id,'recCreated');
  f.flags.failRead=false;const retry=await f.sync({returns:[draft]});assert.equal(retry.created[uuid].id,'recCreated');assert.equal(f.rows.length,3);
});
test('invalid source data or offline read cannot trigger writes or a partial snapshot',async t=>{
  const f=await fixture(t);f.rows[1].fields['档口号']='20328.1.2';
  assert.equal((await f.sync({returns:[draft]})).ok,false);assert.equal(f.rows.length,2);
  assert.equal((await f.sync({returns:[{...draft,stall:'21000'}]})).status,400);
  f.flags.failRead=true;assert.equal((await f.sync()).ok,false);
});
test('explicit permission rejection remains retryable after the permission is fixed',async t=>{
  const f=await fixture(t,{rejectCreate:true});
  const failed=await f.sync({returns:[draft]});assert.equal(failed.failed.length,1);assert.equal(f.rows.length,2);
  f.flags.rejectCreate=false;await f.restart();
  const success=await f.sync({returns:[draft]});assert.equal(success.created[uuid].id,'recCreated');assert.equal(f.rows.length,3);
});
test('internal API error with HTTP 200 does not allow a blind second write',async t=>{
  const f=await fixture(t,{serverErrorAfterWrite:true});
  assert.equal((await f.sync({returns:[draft]})).failed.length,1);
  await f.restart();assert.equal((await f.sync({returns:[draft]})).failed.length,1);
  assert.equal(f.rows.length,3);
});
test('phone resolves wiki link and selects another table without changing the gateway default',async t=>{
  const f=await fixture(t);
  assert.equal((await f.sync({url:'https://tenant.feishu.cn/wiki/node?table=tblOther&view=vewOther'},'wrong','/api/source')).status,401);
  const resolved=await f.sync({url:'https://tenant.feishu.cn/wiki/node?table=tblOther&view=vewOther'},f.config.accessToken,'/api/source');
  assert.equal(resolved.source.appToken,'newBase');assert.equal(resolved.source.title,'另一张清单');
  const other=await f.sync({source:resolved.source});assert.equal(other.records[0].id,'recOther');
  assert.equal((await f.sync()).records[0].id,'recA');
  assert.equal(f.calls.filter(([method,path])=>method==='POST'&&path.endsWith('/records')).length,0);
});
test('source configuration validates links and identifiers before any Feishu call',async t=>{
  const f=await fixture(t);const initial=f.calls.length;
  for(const url of ['http://tenant.feishu.cn/base/base?table=table&view=view','https://evil.test/base/base?table=table&view=view','https://tenant.feishu.cn/share/base/view/shared']) {
    assert.equal((await f.sync({url},f.config.accessToken,'/api/source')).ok,false);
  }
  assert.equal((await f.sync({source:{appToken:'../bad',tableId:'table',viewId:'view'}})).ok,false);
  assert.equal(f.calls.length,initial);
  const direct=await f.sync({url:'https://tenant.feishu.cn/base/base?table=table&view=view'},f.config.accessToken,'/api/source');
  assert.equal(direct.ok,true);assert.equal(direct.source.appToken,'base');
});
