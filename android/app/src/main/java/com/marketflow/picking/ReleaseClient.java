package com.marketflow.picking;

import org.json.*;
import java.io.*;
import java.net.*;

/** Public release metadata only. Never uses the Feishu client or its credentials. */
final class ReleaseClient {
    static final String REPOSITORY="https://github.com/zfun3018/market-picking-android";
    static final String LATEST=REPOSITORY+"/releases/latest";
    static final String GUIDE=REPOSITORY+"/blob/main/docs/飞书配置教程.md";
    static final String API="https://api.github.com/repos/zfun3018/market-picking-android/releases/latest";
    static final String ASSET_NAME="MarketPicking.apk";
    interface Transport { JSONObject get() throws Exception; }
    private static final class ReleaseError extends IOException {ReleaseError(String message){super(message);}}
    private final Transport transport;
    ReleaseClient(){this(ReleaseClient::readHttp);}
    ReleaseClient(Transport transport){this.transport=transport;}
    JSONObject check(String currentVersion) throws Exception {
        JSONObject release=null;
        for(int attempt=0;attempt<2;attempt++){
            try{release=transport.get();break;}
            catch(ReleaseError e){throw e;}
            catch(IOException e){if(attempt==1)throw new IOException("暂时无法访问GitHub，请检查手机网络，或稍后重试；也可直接打开发布页");}
        }
        return parse(release,currentVersion);
    }
    static JSONObject parse(JSONObject release,String currentVersion) throws Exception {
        if(release.optBoolean("draft")||release.optBoolean("prerelease"))throw new IOException("发布渠道没有可用的稳定版本");
        String version=release.getString("tag_name");int[] newest=versionParts(version),current=versionParts(currentVersion);
        boolean newer=false;for(int i=0;i<3;i++){if(newest[i]!=current[i]){newer=newest[i]>current[i];break;}}
        JSONArray assets=release.getJSONArray("assets");String download="";
        for(int i=0;i<assets.length();i++){
            JSONObject asset=assets.getJSONObject(i);
            if(ASSET_NAME.equals(asset.optString("name"))){
                download=asset.optString("browser_download_url");
                String expected=REPOSITORY+"/releases/download/"+version+"/"+ASSET_NAME;
                if(!download.equals(expected)||asset.optLong("size")<=0)throw new IOException("新版安装包地址无效，请到项目发布页核对");
                break;
            }
        }
        if(download.isEmpty())throw new IOException("该版本尚未上传安装包，请稍后重试或查看发布页");
        String notes=release.optString("body");if(notes.length()>4000)notes=notes.substring(0,4000)+"…";
        return new JSONObject().put("version",version).put("newer",newer).put("download",download).put("notes",notes);
    }
    static int[] versionParts(String value) {
        if(value==null||!value.matches("v?[0-9]{1,6}\\.[0-9]{1,6}(?:\\.[0-9]{1,6})?"))throw new IllegalArgumentException("版本格式无效，请到项目发布页核对");
        String[] parts=value.replaceFirst("^v","").split("\\.");int[] result=new int[3];for(int i=0;i<parts.length;i++)result[i]=Integer.parseInt(parts[i]);return result;
    }
    private static JSONObject readHttp() throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(API).openConnection();
        try {
            c.setConnectTimeout(12000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept","application/vnd.github+json");c.setRequestProperty("User-Agent","MarketPicking-Android");
            c.setRequestProperty("Connection","close");
            int status=c.getResponseCode();
            if(status==404)throw new ReleaseError("项目尚未发布稳定版本，请稍后再检查");
            if(status==403||status==429)throw new ReleaseError("GitHub检查次数受限，请稍后重试或直接打开发布页");
            if(status!=200)throw new ReleaseError("无法读取GitHub版本信息（HTTP "+status+"），可直接打开发布页");
            try(InputStream input=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] buffer=new byte[8192];int n;while((n=input.read(buffer))!=-1){if(out.size()+n>1024*1024)throw new IOException("发布信息过大，请直接查看发布页");out.write(buffer,0,n);}return new JSONObject(out.toString("UTF-8"));
            }
        }catch(JSONException e){throw new ReleaseError("GitHub版本信息格式异常，请稍后重试或直接打开发布页");}
        finally{c.disconnect();}
    }
}
