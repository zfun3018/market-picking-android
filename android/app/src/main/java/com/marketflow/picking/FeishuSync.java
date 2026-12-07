package com.marketflow.picking;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

final class FeishuSync {
    private final SharedPreferences preferences;
    private final SecretStore secrets;
    private FeishuClient client;
    FeishuSync(Context context){preferences=context.getSharedPreferences("market_v03",Context.MODE_PRIVATE);secrets=new SecretStore(context);}
    JSONObject source(){try{String raw=preferences.getString("direct/source","");return raw.isEmpty()?null:new JSONObject(raw);}catch(JSONException e){return null;}}
    String appId(){return preferences.getString("direct/appId","");}
    boolean isConfigured(){return source()!=null&&secrets.exists();}
    private JSONObject legacySource(){try{return new JSONObject(preferences.getString("source/"+preferences.getString("endpoint",""),"{}"));}catch(JSONException e){return null;}}
    private String scope(){
        JSONObject s=source();if(s==null){String endpoint=preferences.getString("endpoint","");JSONObject old=legacySource();return endpoint+(old==null||!old.has("appToken")?"":"/source/"+old.optString("appToken")+"/"+old.optString("tableId")+"/"+old.optString("viewId"));}
        return "direct/"+appId()+"/"+s.optString("appToken")+"/"+s.optString("tableId")+"/"+s.optString("viewId");
    }
    private String key(){return "snapshot/"+scope();}
    private String cursorKey(int floor){return "cursor/v04/"+scope()+"/"+floor;}
    float cursorX(int floor){return preferences.getFloat(cursorKey(floor)+"/x",.5f);}
    float cursorY(int floor){return preferences.getFloat(cursorKey(floor)+"/y",.58f);}
    boolean hasCursor(int floor){return preferences.contains(cursorKey(floor)+"/x");}
    void saveCursor(int floor,float x,float y){if(Float.isNaN(x)||Float.isInfinite(x)||Float.isNaN(y)||Float.isInfinite(y))return;preferences.edit().putFloat(cursorKey(floor)+"/x",Math.max(0,Math.min(1,x))).putFloat(cursorKey(floor)+"/y",Math.max(0,Math.min(1,y))).commit();}
    long lastUpdated(){return preferences.getLong("updated/"+scope(),0);}
    String sourceTitle(){JSONObject s=source();return s==null?"未直连 · 点此填写链接与应用凭据":s.optString("title","多维表格");}
    String sourceUrl(){JSONObject s=source();if(s==null)s=legacySource();return s==null?"":s.optString("url");}
    private static boolean sameSource(JSONObject a,JSONObject b){if(a==null||b==null)return false;for(String k:new String[]{"appToken","tableId","viewId"})if(!a.optString(k).equals(b.optString(k)))return false;return true;}
    String effectiveSecret(String id,String entered){
        if(!entered.trim().isEmpty())return entered.trim();
        if(id.equals(appId())&&secrets.exists()){try{return new JSONObject(secrets.read()).getString("appSecret");}catch(JSONException e){throw new IllegalStateException("请重新填写 App Secret");}}
        throw new IllegalArgumentException("请填写 App Secret");
    }
    JSONObject check(String id,String secret,String url) throws Exception {
        FeishuClient candidate=new FeishuClient(id,secret);JSONObject resolved=candidate.resolve(url);candidate.pull(resolved);
        return new JSONObject().put("appId",id).put("appSecret",secret).put("source",resolved);
    }
    void configure(JSONObject verified) throws Exception {
        JSONObject previous=source();if(previous==null)previous=legacySource();String oldScope=scope();save();
        JSONObject selected=verified.getJSONObject("source");String id=verified.getString("appId");
        // Save the encrypted credential blob before making it active; never put secret into ordinary preferences.
        secrets.write(verified.toString());
        if(!preferences.edit().putString("direct/appId",id).putString("direct/source",selected.toString()).commit())throw new IllegalStateException("本机配置保存失败");
        client=null;
        boolean migrate=!preferences.contains(key())&&sameSource(previous,selected);
        boolean unconnected=oldScope.isEmpty();
        if(migrate||unconnected){
            List<DataStore.Task> prior=new ArrayList<>(DataStore.TASKS);DataStore.TASKS.clear();
            for(DataStore.Task task:prior)if(migrate||task.isDraft())DataStore.TASKS.add(task);
            save();
            if(migrate){SharedPreferences.Editor edit=preferences.edit();for(int f=1;f<=2;f++)for(String axis:new String[]{"x","y"}){
                String old="cursor/v04/"+oldScope+"/"+f+"/"+axis;if(preferences.contains(old))edit.putFloat(cursorKey(f)+"/"+axis,preferences.getFloat(old,.5f));}edit.commit();
                // Old gateway outcomes live on the computer; don't blindly replay a possibly accepted draft.
                for(DataStore.Task task:DataStore.TASKS)if(task.isDraft())journal().put(task.id.substring(11),new JSONObject().put("state","legacy-uncertain"));
            }
        }else restore();
    }
    void restore(){
        String snapshot=preferences.getString(key(),null);if(snapshot==null){if(source()==null&&preferences.getString("endpoint","").isEmpty())DataStore.seedDemo();else DataStore.TASKS.clear();return;}
        try{List<DataStore.Task> rows=decode(new JSONArray(snapshot));DataStore.TASKS.clear();DataStore.TASKS.addAll(rows);}catch(Exception e){DataStore.TASKS.clear();}
    }
    void save(){JSONArray rows=new JSONArray();for(DataStore.Task t:DataStore.TASKS)rows.put(encode(t));if(!preferences.edit().putString(key(),rows.toString()).commit())throw new IllegalStateException("本机存储失败，请释放空间后重试");}
    int pendingCount(){int n=0;for(DataStore.Task t:DataStore.TASKS)if(t.isDraft())n++;return n;}
    JSONObject prepareRequest(boolean submit){
        JSONArray drafts=new JSONArray();if(submit)for(DataStore.Task task:DataStore.TASKS)if(task.isDraft()&&drafts.length()<20){JSONObject row=encode(task);put(row,"id",task.id.substring("return-app-".length()));drafts.put(row);}
        JSONObject request=new JSONObject();put(request,"returns",drafts);return request;
    }
    private FeishuClient.Journal journal(){String prefix="direct-journal/"+scope()+"/";return new FeishuClient.Journal(){
        public JSONObject get(String id) throws Exception {String value=preferences.getString(prefix+id,null);return value==null?null:new JSONObject(value);}
        public void put(String id,JSONObject entry){if(!preferences.edit().putString(prefix+id,entry.toString()).commit())throw new IllegalStateException("退货提交日志保存失败，已停止写入");}
    };}
    JSONObject exchange(JSONObject payload) throws Exception {
        if(!isConfigured())throw new IllegalStateException("请先配置飞书直连");
        if(client==null){JSONObject config=new JSONObject(secrets.read());client=new FeishuClient(config.getString("appId"),config.getString("appSecret"));}
        return client.sync(source(),payload.getJSONArray("returns"),journal());
    }
    String apply(JSONObject response){
        try{
            if(response.optBoolean("ok")&&!sameSource(source(),response.optJSONObject("source")))return "数据源不一致，本机清单未更改";
            Map<String,DataStore.Task> receipts=new LinkedHashMap<>();JSONObject created=response.optJSONObject("created");
            if(created!=null)for(Iterator<String> keys=created.keys();keys.hasNext();){String id=keys.next();receipts.put(id,read(created.getJSONObject(id)));}
            boolean ok=response.optBoolean("ok");List<DataStore.Task> remote=ok?decode(response.getJSONArray("records")):new ArrayList<>(DataStore.TASKS);
            List<DataStore.Task> merged=SnapshotMerger.merge(remote,new ArrayList<>(DataStore.TASKS),receipts);DataStore.TASKS.clear();DataStore.TASKS.addAll(merged);save();
            if(ok)preferences.edit().putLong("updated/"+scope(),System.currentTimeMillis()).apply();
            String message=ok?"已更新 "+response.getJSONArray("records").length()+" 条记录":"拉取未完成，已保留本机清单。"+response.optString("error");
            if(!receipts.isEmpty())message+="\n已录入飞书退货 "+receipts.size()+" 条";
            JSONArray failed=response.optJSONArray("failed");if(failed!=null&&failed.length()>0)message+="\n"+failed.getJSONObject(0).optString("message");
            if(pendingCount()>0)message+="\n待提交退货 "+pendingCount()+" 条";return message;
        }catch(Exception e){return "响应格式异常，已保留本机清单";}
    }
    private static List<DataStore.Task> decode(JSONArray rows) throws Exception {List<DataStore.Task> tasks=new ArrayList<>();Set<String> ids=new HashSet<>();for(int i=0;i<rows.length();i++){DataStore.Task t=read(rows.getJSONObject(i));if(!ids.add(t.id))throw new JSONException("重复源记录");tasks.add(t);}return tasks;}
    private static DataStore.Task read(JSONObject row) throws Exception {
        String type=row.getString("type"),id=row.getString("id"),product=row.getString("product");long qty=row.getLong("quantity"),cents=row.getLong("priceCents");
        if(!(type.equals("pickup")||type.equals("return"))||id.isEmpty()||product.trim().isEmpty()||qty<1||qty>1000000||cents<0||cents>Integer.MAX_VALUE)throw new JSONException("明细无效");
        DataStore.Task task=new DataStore.Task(id,row.getString("stall"),type.equals("pickup")?DataStore.TaskType.PICKUP:DataStore.TaskType.RETURN,product,"",(int)cents,(int)qty);task.done=row.optBoolean("done");task.pendingSync=task.isDraft();return task;
    }
    private static JSONObject encode(DataStore.Task task){JSONObject row=new JSONObject();put(row,"id",task.id);put(row,"stall",task.stallCode);put(row,"product",task.product);put(row,"type",task.type==DataStore.TaskType.PICKUP?"pickup":"return");put(row,"quantity",task.quantity);put(row,"priceCents",task.unitPriceCents);put(row,"done",task.done);return row;}
    private static void put(JSONObject object,String key,Object value){try{object.put(key,value);}catch(JSONException e){throw new IllegalStateException(e);}}
}
