package com.marketflow.picking;

import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.util.*;

/** Direct Feishu API client; all credentials go only to the fixed Feishu origin. */
final class FeishuClient {
    static final String API="https://open.feishu.cn/open-apis";
    interface Transport {JSONObject send(String path,String method,String token,JSONObject body) throws Exception;}
    interface Journal {JSONObject get(String id) throws Exception;void put(String id,JSONObject value) throws Exception;}
    static final class ApiError extends IOException {
        final int code;final boolean definitive;
        ApiError(int code,String path){super("检查步骤："+operation(path)+"\n"+errorText(code));this.code=code;definitive=code>=1254000&&code<1255000||code>=99991600&&code<99991700||code==99991400;}
    }
    static String errorText(int code){
        String suffix="\n错误码："+code+"。可在配置教程中按错误码排查。";
        if(code==10003||code==10014||code==99991661)return "应用凭据无效。\n1. 在开放平台的同一个自建应用中复制 App ID 和 App Secret。\n2. 如果重置过 Secret，请重新填写；不要填写表格 App Token。"+suffix;
        if(code==99991672)return "应用缺少接口权限。\n1. 开放平台 → 权限管理 → 开通 bitable:app（查看、编辑和管理多维表格）。\n2. 使用 /wiki/ 链接时再开通 wiki:wiki:readonly。\n3. 版本管理与发布 → 创建版本 → 发布并完成管理员审批，随后重试。"+suffix;
        if(code==1254302)return "多维表格高级权限拒绝访问。\n请用表格所有者账号打开右上角 … → 更多 → 添加文档应用，找到 App ID 对应的应用，按飞书要求授予可管理权限。\n同时检查高级权限规则是否允许该应用读取和新增目标数据表的记录。仅在开放平台开通权限不足以访问这张表。"+suffix;
        if(code==131006||code==99991679||code==99991669)return "飞书拒绝访问，可能是目标文档未授权或数据范围受限。\n1. 用文档所有者账号打开目标多维表格。\n2. 右上角 … → 更多 → 添加文档应用，添加 App ID 对应的应用并允许编辑。\n3. 检查知识库节点阅读权限、高级权限及开放平台数据范围，确认应用版本已发布。\n仅把链接分享给自己的账号不能给应用授权。"+suffix;
        if(code==1254003||code==1254004||code==1254005||code==1254040||code==1254041||code==1254042||code==1254043)return "表格、数据表或视图不存在，或当前应用不可见。\n从目标表的目标视图重新复制含 table= 和 view= 的完整地址；不要使用分享短链。确认应用已被添加到该文档，再重新验证并保存。"+suffix;
        if(code==99991663||code==99991668)return "应用访问凭证已失效。请重新验证飞书配置；若仍失败，请确认应用未停用且 Secret 未被重置。"+suffix;
        if(code==99991400)return "飞书请求过于频繁，请稍后重试";
        return "飞书未能完成此步骤。请依次检查应用是否发布、目标表是否添加文档应用、链接及五列字段是否正确。若仍失败，请将此错误码与检查步骤提供给维护者，不要发送 App Secret。"+suffix;
    }
    static String operation(String path){
        if(path.contains("/auth/"))return "应用凭据认证";
        if(path.contains("/wiki/"))return "知识库链接解析";
        if(path.contains("/fields"))return "多维表格字段读取";
        if(path.contains("/views/"))return "目标视图访问";
        if(path.contains("/records"))return "拿退货记录读写";
        return "多维表格访问";
    }
    private final String appId,secret;private final Transport transport;
    private String accessToken;private long validUntil;
    FeishuClient(String id,String secret){this(id,secret,FeishuClient::http);}
    FeishuClient(String id,String secret,Transport transport){
        if(id==null||!id.matches("cli_[a-zA-Z0-9]+")||secret==null||!secret.matches("[a-zA-Z0-9_-]{8,256}"))throw new IllegalArgumentException("请填写有效的 App ID 和 App Secret");
        appId=id;this.secret=secret;this.transport=transport;
    }
    private JSONObject send(String path,String method,String token,JSONObject body) throws Exception {
        JSONObject result=transport.send(path,method,token,body);
        int code=result.optInt("code",-1);if(code!=0)throw new ApiError(code,path);return result;
    }
    private String token() throws Exception {
        if(accessToken!=null&&validUntil>System.currentTimeMillis())return accessToken;
        JSONObject body=new JSONObject().put("app_id",appId).put("app_secret",secret);
        JSONObject result=send("/auth/v3/tenant_access_token/internal","POST",null,body);
        accessToken=result.getString("tenant_access_token");validUntil=System.currentTimeMillis()+Math.max(0,result.getLong("expire")-120)*1000;return accessToken;
    }
    private JSONObject call(String path,String method,JSONObject body) throws Exception {
        try{return send(path,method,token(),body);}catch(ApiError e){
            if(!"GET".equals(method)||!(e.code==99991663||e.code==99991668))throw e;
            accessToken=null;return send(path,method,token(),body);
        }
    }
    static JSONObject link(String value) throws Exception {
        if(value==null||value.length()>2048)throw new IllegalArgumentException("请粘贴完整飞书链接");
        URI uri;try{uri=new URI(value.trim());}catch(Exception e){throw new IllegalArgumentException("飞书链接格式无效");}
        String host=uri.getHost();if(!"https".equals(uri.getScheme())||host==null||!(host.equals("feishu.cn")||host.endsWith(".feishu.cn"))||uri.getRawUserInfo()!=null||uri.getPort()!=-1&&uri.getPort()!=443)throw new IllegalArgumentException("请使用 https:// 开头的飞书链接");
        java.util.regex.Matcher match=java.util.regex.Pattern.compile("^/(wiki|base)/([a-zA-Z0-9]+)/?$").matcher(uri.getPath());
        if(!match.matches())throw new IllegalArgumentException("请使用地址栏完整链接，不使用 share 分享视图链接");
        Map<String,String> query=new HashMap<>();if(uri.getRawQuery()!=null)for(String part:uri.getRawQuery().split("&")){String[] pair=part.split("=",2);if(pair.length==2)query.put(pair[0],URLDecoder.decode(pair[1],"UTF-8"));}
        String table=query.get("table"),view=query.get("view");if(table==null||view==null||!table.matches("tbl[a-zA-Z0-9]+")||!view.matches("vew[a-zA-Z0-9]+"))throw new IllegalArgumentException("链接需同时包含 table= 和 view=，请复制浏览器地址栏完整链接");
        return new JSONObject().put("kind",match.group(1)).put("node",match.group(2)).put("tableId",table).put("viewId",view).put("url",uri.toString());
    }
    JSONObject resolve(String url) throws Exception {
        JSONObject source=link(url);String base=source.getString("node"),title="多维表格";
        if("wiki".equals(source.getString("kind"))){JSONObject node=call("/wiki/v2/spaces/get_node?token="+base,"GET",null).getJSONObject("data").getJSONObject("node");
            if(!"bitable".equals(node.optString("obj_type")))throw new IOException("该知识库节点不是多维表格");base=node.getString("obj_token");title=node.optString("title",title);}
        if(!base.matches("[a-zA-Z0-9]+"))throw new IOException("飞书表格标识无效");
        source.put("appToken",base).put("title",title);validate(source);
        if("base".equals(source.getString("kind"))) {
            JSONObject app=call("/bitable/v1/apps/"+base,"GET",null).getJSONObject("data").getJSONObject("app");source.put("title",app.optString("name",title));
        }
        return source;
    }
    private static String base(JSONObject s) throws Exception {
        for(String k:new String[]{"appToken","tableId","viewId"})if(!s.getString(k).matches("[a-zA-Z0-9]+"))throw new IOException("数据源标识无效");
        return "/bitable/v1/apps/"+s.getString("appToken")+"/tables/"+s.getString("tableId");
    }
    void validate(JSONObject source) throws Exception {
        String path=base(source),page=null;Map<String,Integer> fields=new HashMap<>();Set<String> seen=new HashSet<>();
        do{JSONObject data=call(path+"/fields?page_size=100"+(page==null?"":"&page_token="+enc(page)),"GET",null).getJSONObject("data");
            JSONArray items=data.getJSONArray("items");for(int i=0;i<items.length();i++){JSONObject f=items.getJSONObject(i);fields.put(f.getString("field_name"),f.getInt("type"));}
            page=nextPage(data,seen);
        }while(page!=null);
        String[] names={"档口号","商品信息","数量","单价","拿/退"};int[] types={1,1,2,2,3};
        String[] typeNames={"文本","文本","数字（正整数）","数字/货币（单件成本价）","单选（预先添加拿货、退货两个选项）"};
        for(int i=0;i<names.length;i++)if(!Integer.valueOf(types[i]).equals(fields.get(names[i])))throw new IOException("检查步骤：多维表格字段读取\n"+(fields.containsKey(names[i])?"字段类型不匹配":"缺少字段")+"：“"+names[i]+"”。\n在飞书数据表中将此列命名为“"+names[i]+"”，类型设为"+typeNames[i]+"；列名中的标点和空格也必须一致。修改后重新验证。原清单保留。" );
        JSONObject view=call(path+"/views/"+source.getString("viewId"),"GET",null).getJSONObject("data").getJSONObject("view");
        if(!source.getString("viewId").equals(view.getString("view_id")))throw new IOException("目标视图不可访问");
    }
    JSONArray pull(JSONObject source) throws Exception {
        String path=base(source)+"/records?page_size=500&view_id="+source.getString("viewId"),page=null;Map<String,JSONObject> records=new LinkedHashMap<>();Set<String> seen=new HashSet<>();
        do{JSONObject data=call(path+(page==null?"":"&page_token="+enc(page)),"GET",null).getJSONObject("data");JSONArray rows=data.getJSONArray("items");
            for(int i=0;i<rows.length();i++){JSONObject row=rows.getJSONObject(i);JSONObject f=row.optJSONObject("fields");if(f==null||empty(f))continue;
                try{JSONObject task=task(row);records.put(task.getString("id"),task);}catch(Exception e){throw new IOException("记录 "+row.optString("record_id")+" 字段无效，请检查档口号、商品、数量、单价和拿/退；原清单已保留");}}
            page=nextPage(data,seen);if(records.size()>10000)throw new IOException("记录过多，请缩小视图范围");
        }while(page!=null);
        JSONArray result=new JSONArray();for(JSONObject task:records.values())result.put(task);return result;
    }
    private static boolean empty(JSONObject f){for(Iterator<String> keys=f.keys();keys.hasNext();)if(!text(f.opt(keys.next())).isEmpty())return false;return true;}
    private static String nextPage(JSONObject data,Set<String> seen) throws Exception {
        if(!data.has("has_more"))throw new IOException("分页响应异常");if(!data.getBoolean("has_more"))return null;
        String next=data.optString("page_token");if(next.isEmpty()||!seen.add(next)||seen.size()>100)throw new IOException("飞书分页异常");return next;
    }
    static JSONObject task(JSONObject row) throws Exception {
        JSONObject f=row.getJSONObject("fields");String id=row.getString("record_id"),stall=text(f.opt("档口号")),product=text(f.opt("商品信息")),kind=text(f.opt("拿/退"));
        if(!id.matches("rec[\\w-]+")||!DataStore.isUsableStallCode(stall)||product.isEmpty()||product.length()>160||!(kind.equals("拿货")||kind.equals("退货")))throw new IOException("记录字段无效");
        int qty=new BigDecimal(text(f.opt("数量"))).intValueExact(),cents=new BigDecimal(text(f.opt("单价"))).movePointRight(2).intValueExact();if(qty<1||qty>1000000||cents<0)throw new IOException("数量单价无效");
        return new JSONObject().put("id",id).put("stall",stall).put("product",product).put("quantity",qty).put("priceCents",cents).put("type",kind.equals("拿货")?"pickup":"return");
    }
    static String text(Object value){if(value==null||value==JSONObject.NULL)return "";if(value instanceof JSONArray){StringBuilder s=new StringBuilder();JSONArray a=(JSONArray)value;for(int i=0;i<a.length();i++)s.append(text(a.opt(i)));return s.toString();}if(value instanceof JSONObject){JSONObject o=(JSONObject)value;return text(o.opt(o.has("text")?"text":"name"));}return String.valueOf(value).trim();}
    JSONObject sync(JSONObject source,JSONArray drafts,Journal journal) throws Exception {
        JSONObject result=new JSONObject().put("source",source).put("created",new JSONObject()).put("failed",new JSONArray());
        try{
            validate(source);JSONArray records=pull(source);
            for(int i=0;i<drafts.length();i++){
                JSONObject draft=drafts.getJSONObject(i);String id=draft.getString("id");if(!id.matches("[0-9a-fA-F]{8}-(?:[0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}"))throw new IOException("退货提交编号无效");
                JSONObject fields=new JSONObject().put("档口号",draft.getString("stall")).put("商品信息",draft.getString("product")).put("数量",draft.getInt("quantity")).put("单价",BigDecimal.valueOf(draft.getLong("priceCents"),2)).put("拿/退","退货");
                JSONObject prior=journal.get(id);
                if(prior!=null&&prior.has("task")){result.getJSONObject("created").put(id,prior.getJSONObject("task"));continue;}
                if(prior!=null&&!"retryable".equals(prior.optString("state"))){result.getJSONArray("failed").put(new JSONObject().put("id",id).put("message","该退货写入结果待核实，请先核对飞书，暂不重复创建"));continue;}
                journal.put(id,new JSONObject().put("state","uncertain"));
                try{
                    JSONObject record=call(base(source)+"/records?client_token="+id,"POST",new JSONObject().put("fields",fields)).getJSONObject("data").getJSONObject("record");
                    JSONObject saved=task(new JSONObject().put("record_id",record.getString("record_id")).put("fields",fields));
                    journal.put(id,new JSONObject().put("state","created").put("task",saved));result.getJSONObject("created").put(id,saved);
                }catch(Exception e){boolean retry=e instanceof ApiError&&((ApiError)e).definitive;if(retry)journal.put(id,new JSONObject().put("state","retryable"));
                    result.getJSONArray("failed").put(new JSONObject().put("id",id).put("message",safeMessage(e)+(retry?"；修正后可再次提交":"；结果待核实，请勿重新录入")));}
            }
            if(drafts.length()>0)records=pull(source);result.put("ok",true).put("records",records);
        }catch(Exception e){result.put("ok",false).put("error",safeMessage(e));}
        return result;
    }
    static String safeMessage(Exception e){
        if(e instanceof UnknownHostException||e instanceof ConnectException)return "无法连接飞书，请检查手机网络、DNS或代理后重试；这通常不是表格权限问题。本机清单已保留。";
        if(e instanceof javax.net.ssl.SSLException)return "飞书安全连接未建立，请检查手机日期时间、网络或代理的证书设置后重试。本机清单已保留。";
        return e instanceof IOException||e instanceof IllegalArgumentException?e.getMessage():"飞书响应异常，本机清单已保留";
    }
    private static String enc(String value) throws Exception{return URLEncoder.encode(value,"UTF-8");}
    private static JSONObject http(String path,String method,String token,JSONObject body) throws Exception {
        if(!path.startsWith("/")||path.contains("\r")||path.contains("\n"))throw new IOException("请求路径无效");
        HttpURLConnection connection=(HttpURLConnection)new URL(API+path).openConnection();
        try{connection.setConnectTimeout(12000);connection.setReadTimeout(20000);connection.setInstanceFollowRedirects(false);connection.setRequestMethod(method);
            if(token!=null)connection.setRequestProperty("Authorization","Bearer "+token);connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
            if(body!=null){byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);connection.setDoOutput(true);connection.setFixedLengthStreamingMode(bytes.length);try(OutputStream stream=connection.getOutputStream()){stream.write(bytes);}}
            int status=connection.getResponseCode();if(status>=300&&status<400)throw new IOException("飞书接口返回重定向，已停止请求");
            InputStream stream=status>=400?connection.getErrorStream():connection.getInputStream();if(stream==null)throw new IOException("飞书连接失败（HTTP "+status+"）");
            try(InputStream input=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buffer=new byte[8192];int n;while((n=input.read(buffer))!=-1){if(out.size()+n>8*1024*1024)throw new IOException("飞书响应过大，请缩小视图范围");out.write(buffer,0,n);}JSONObject result=new JSONObject(out.toString("UTF-8"));if(status>=400&&result.optInt("code",0)==0)throw new IOException("飞书连接失败（HTTP "+status+"）");return result;}
        }catch(SocketTimeoutException e){throw new IOException("连接飞书超时，请检查手机网络后重试");}catch(JSONException e){throw new IOException("飞书响应格式异常");}finally{connection.disconnect();}
    }
}
