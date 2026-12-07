package com.marketflow.picking;
import org.junit.Test;
import org.json.*;
import java.util.*;
import java.io.IOException;
import static org.junit.Assert.*;

public class FeishuClientTest {
    static final String ID="5f82a600-ae6b-4b54-b318-29f942b1199d";
    private JSONObject row(String id) throws Exception{return new JSONObject().put("record_id",id).put("fields",new JSONObject().put("档口号","20328.1").put("商品信息","灰色XL").put("数量",2).put("单价",80).put("拿/退","退货"));}
    private JSONObject ok(JSONObject data) throws Exception{return new JSONObject().put("code",0).put("data",data);}
    class Fake implements FeishuClient.Transport,FeishuClient.Journal {
        final List<String> calls=new ArrayList<>();final Map<String,JSONObject> journal=new HashMap<>();int writes=0;boolean offline=false,lost=false,reject=false,afterWriteFail=false;JSONObject lastFields;
        public JSONObject get(String id){return journal.get(id);}public void put(String id,JSONObject entry){journal.put(id,entry);}
        public JSONObject send(String path,String method,String token,JSONObject body) throws Exception {
            calls.add(method+" "+path);
            if(path.contains("/auth/")){assertNull(token);assertEquals("cli_test",body.getString("app_id"));return new JSONObject().put("code",0).put("tenant_access_token","test-token").put("expire",7200);}
            assertEquals("test-token",token);if(offline)throw new IOException("网络中断");
            if(path.contains("/wiki/"))return ok(new JSONObject().put("node",new JSONObject().put("obj_type","bitable").put("obj_token","baseA").put("title","测试表")));
            if(path.contains("/fields")){JSONArray fields=new JSONArray();String[] names={"档口号","商品信息","数量","单价","拿/退"};int[] types={1,1,2,2,3};for(int i=0;i<5;i++)fields.put(new JSONObject().put("field_name",names[i]).put("type",types[i]));return ok(new JSONObject().put("items",fields).put("has_more",false));}
            if(path.contains("/views/"))return ok(new JSONObject().put("view",new JSONObject().put("view_id","vewA")));
            if(path.equals("/bitable/v1/apps/baseA"))return ok(new JSONObject().put("app",new JSONObject().put("name","测试表")));
            if(method.equals("POST")){assertTrue(path.contains("client_token="+ID));if(reject)return new JSONObject().put("code",1254302);writes++;lastFields=body.getJSONObject("fields");if(lost)throw new IOException("回复丢失");if(afterWriteFail)offline=true;return ok(new JSONObject().put("record",new JSONObject().put("record_id","recCreated")));}
            assertTrue(path.contains("view_id=vewA"));boolean second=path.contains("page_token=");JSONObject data=new JSONObject().put("items",new JSONArray().put(row(second?"recB":"recA"))).put("has_more",!second);if(!second)data.put("page_token","next");return ok(data);
        }
    }
    private FeishuClient client(Fake f){return new FeishuClient("cli_test","test-secret-123",f);}
    private String url(boolean wiki){return "https://tenant.feishu.cn/"+(wiki?"wiki/nodeA":"base/baseA")+"?table=tblA&view=vewA";}
    private JSONArray draft() throws Exception{return new JSONArray().put(new JSONObject().put("id",ID).put("stall","20328.1").put("product","灰色XL").put("quantity",2).put("priceCents",8000));}
    @Test public void invalidLinksNeverSendCredentials() throws Exception {Fake f=new Fake();for(String url:new String[]{"https://evil.com/base/b?table=tblA&view=vewA","http://t.feishu.cn/base/b?table=tblA&view=vewA","https://t.feishu.cn/share/base/view/shared","https://t.feishu.cn/base/b?table=tblA"})try{client(f).resolve(url);fail();}catch(IllegalArgumentException expected){}assertTrue(f.calls.isEmpty());}
    @Test public void wikiResolutionAndAllPagesRemainReadOnly() throws Exception {Fake f=new Fake();FeishuClient c=client(f);JSONObject s=c.resolve(url(true));assertEquals("测试表",s.getString("title"));JSONObject r=c.sync(s,new JSONArray(),f);assertTrue(r.getBoolean("ok"));assertEquals(2,r.getJSONArray("records").length());assertEquals("20328.1",r.getJSONArray("records").getJSONObject(0).getString("stall"));assertEquals(0,f.writes);assertEquals(1,f.calls.stream().filter(p->p.contains("/auth/")).count());}
    @Test public void directBaseUrlWorks() throws Exception {assertEquals("baseA",client(new Fake()).resolve(url(false)).getString("appToken"));}
    @Test public void retryAndRecreatedClientDoNotDuplicateReturn() throws Exception {Fake f=new Fake();FeishuClient c=client(f);JSONObject s=c.resolve(url(true));JSONObject r=c.sync(s,draft(),f);assertEquals("recCreated",r.getJSONObject("created").getJSONObject(ID).getString("id"));client(f).sync(s,draft(),f);assertEquals(1,f.writes);assertEquals(5,f.lastFields.length());assertEquals(80,f.lastFields.getInt("单价"));assertEquals(2,f.lastFields.getInt("数量"));}
    @Test public void lostWriteReplyStopsBlindRetries() throws Exception {Fake f=new Fake();f.lost=true;FeishuClient c=client(f);JSONObject s=c.resolve(url(true));assertEquals(1,c.sync(s,draft(),f).getJSONArray("failed").length());client(f).sync(s,draft(),f);assertEquals(1,f.writes);}
    @Test public void explicitPermissionRejectionCanBeRetried() throws Exception {Fake f=new Fake();f.reject=true;FeishuClient c=client(f);JSONObject s=c.resolve(url(true));c.sync(s,draft(),f);assertEquals("retryable",f.get(ID).getString("state"));f.reject=false;c.sync(s,draft(),f);assertEquals(1,f.writes);}
    @Test public void offlineReadPreventsWrites() throws Exception {Fake f=new Fake();FeishuClient c=client(f);JSONObject s=c.resolve(url(true));f.offline=true;assertFalse(c.sync(s,draft(),f).getBoolean("ok"));assertEquals(0,f.writes);assertTrue(f.journal.isEmpty());}
    @Test public void receiptSurvivesReadFailureAfterSuccessfulWrite() throws Exception {Fake f=new Fake();FeishuClient c=client(f);JSONObject s=c.resolve(url(true));f.afterWriteFail=true;JSONObject r=c.sync(s,draft(),f);assertFalse(r.getBoolean("ok"));assertEquals("recCreated",r.getJSONObject("created").getJSONObject(ID).getString("id"));assertEquals(1,f.writes);}
    @Test public void richTextAndDecimalPricesAreParsedExactly() throws Exception {JSONObject row=row("rec1");row.getJSONObject("fields").put("商品信息",new JSONArray().put(new JSONObject().put("text","灰色")).put(new JSONObject().put("text","XL"))).put("单价",12.35);JSONObject task=FeishuClient.task(row);assertEquals("灰色XL",task.getString("product"));assertEquals(1235,task.getInt("priceCents"));}
    @Test public void journalMustBeDurableBeforeAnyWrite() throws Exception {Fake f=new Fake();FeishuClient c=client(f);JSONObject s=c.resolve(url(true));FeishuClient.Journal broken=new FeishuClient.Journal(){public JSONObject get(String id){return null;}public void put(String id,JSONObject value)throws Exception{throw new IOException("日志存储失败");}};assertFalse(c.sync(s,draft(),broken).getBoolean("ok"));assertEquals(0,f.writes);}
    @Test public void fractionalQuantityAndExcessPrecisionAreRejected() throws Exception {JSONObject row=row("rec1");row.getJSONObject("fields").put("数量",1.5);try{FeishuClient.task(row);fail();}catch(ArithmeticException expected){}row.getJSONObject("fields").put("数量",1).put("单价",12.345);try{FeishuClient.task(row);fail();}catch(ArithmeticException expected){}}
    @Test public void unknownFloorIdentifiersAreImportedWithoutLosingTheirTextOrQuantities() throws Exception {
        for(String stall:new String[]{"abc.1","临时档口","30328"}) {
            JSONObject row=row("rec1");row.getJSONObject("fields").put("档口号",stall).put("数量",7);
            JSONObject task=FeishuClient.task(row);assertEquals(stall,task.getString("stall"));assertEquals(7,task.getInt("quantity"));
            DataStore.Task decoded=new DataStore.Task(task.getString("id"),task.getString("stall"),DataStore.TaskType.RETURN,task.getString("product"),"",task.getInt("priceCents"),task.getInt("quantity"));
            assertEquals(3,new DataStore.StallGroup(decoded.stallCode).floor);
        }
    }
    @Test public void mixedKnownAndUnknownFloorRecordsDoNotAbortManualRefresh() throws Exception {
        Fake f=new Fake(){@Override public JSONObject send(String path,String method,String token,JSONObject body)throws Exception {
            JSONObject result=super.send(path,method,token,body);
            if(path.contains("/records?")&&method.equals("GET")&&path.contains("page_token="))result.getJSONObject("data").getJSONArray("items").getJSONObject(0).getJSONObject("fields").put("档口号","临时档口");
            return result;
        }};
        FeishuClient c=client(f);JSONObject result=c.sync(c.resolve(url(true)),new JSONArray(),f);
        assertTrue(result.getBoolean("ok"));assertEquals(2,result.getJSONArray("records").length());
        assertEquals("临时档口",result.getJSONArray("records").getJSONObject(1).getString("stall"));assertEquals(0,f.writes);
    }
}
