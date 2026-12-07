package com.marketflow.picking;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.IOException;

public class ReleaseClientTest {
    private JSONObject release(String version) throws Exception {
        return new JSONObject().put("tag_name",version).put("draft",false).put("prerelease",false).put("body","新版说明")
            .put("assets",new JSONArray().put(new JSONObject().put("name",ReleaseClient.ASSET_NAME).put("size",123456)
            .put("browser_download_url",ReleaseClient.REPOSITORY+"/releases/download/"+version+"/"+ReleaseClient.ASSET_NAME)));
    }
    @Test public void stableUpdateUsesOnlyOfficialAssetAndRetainsReleaseNotes() throws Exception {
        JSONObject result=new ReleaseClient(()->release("v0.8")).check("0.7");assertTrue(result.getBoolean("newer"));assertEquals("新版说明",result.getString("notes"));assertTrue(result.getString("download").startsWith(ReleaseClient.REPOSITORY+"/releases/download/"));
    }
    @Test public void numericVersionComparisonHandlesPatchAndMultiDigitComponents() throws Exception {
        assertTrue(ReleaseClient.parse(release("v0.10"),"0.9").getBoolean("newer"));
        assertTrue(ReleaseClient.parse(release("v0.7.1"),"0.7").getBoolean("newer"));
        assertFalse(ReleaseClient.parse(release("v0.7.0"),"0.7").getBoolean("newer"));
        assertFalse(ReleaseClient.parse(release("v0.6"),"0.7").getBoolean("newer"));
    }
    @Test public void externalOrModifiedAssetUrlsAreRejected() throws Exception {
        for(String url:new String[]{"https://evil.example/MarketPicking.apk",ReleaseClient.REPOSITORY+"/releases/download/v0.8/MarketPicking.apk?extra=1","http://github.com/zfun3018/market-picking-android/releases/download/v0.8/MarketPicking.apk"}) {
            JSONObject r=release("v0.8");r.getJSONArray("assets").getJSONObject(0).put("browser_download_url",url);
            try{ReleaseClient.parse(r,"0.7");fail();}catch(IOException expected){}
        }
    }
    @Test public void draftsPrereleasesAndMissingApksCannotProduceAnUpdate() throws Exception {
        for(String flag:new String[]{"draft","prerelease"})try{ReleaseClient.parse(release("v0.8").put(flag,true),"0.7");fail();}catch(IOException expected){}
        try{ReleaseClient.parse(release("v0.8").put("assets",new JSONArray()),"0.7");fail();}catch(IOException expected){}
        JSONObject empty=release("v0.8");empty.getJSONArray("assets").getJSONObject(0).put("size",0);
        try{ReleaseClient.parse(empty,"0.7");fail();}catch(IOException expected){}
    }
    @Test public void malformedVersionsAndReleaseNotesAreBounded() throws Exception {
        for(String version:new String[]{"main","v0.8-beta","v0.8/../../payload","0.9999999999"})try{ReleaseClient.parse(release(version),"0.7");fail();}catch(IllegalArgumentException expected){}
        assertTrue(ReleaseClient.parse(release("v0.8").put("body",new String(new char[5000]).replace('\0','x')),"0.7").getString("notes").length()<=4001);
    }
    @Test public void interruptedReadRetriesOnceAndCanRecover() throws Exception {
        final int[] calls={0};ReleaseClient client=new ReleaseClient(()->{if(calls[0]++==0)throw new IOException("unexpected end of stream");return release("v0.7.1");});
        assertTrue(client.check("0.7").getBoolean("newer"));assertEquals(2,calls[0]);
    }
    @Test public void repeatedConnectionFailureShowsChineseRecoveryAndHidesInternalError() throws Exception {
        final int[] calls={0};ReleaseClient client=new ReleaseClient(()->{calls[0]++;throw new IOException("unexpected end of stream internal-address");});
        try{client.check("0.7");fail();}catch(IOException e){assertTrue(e.getMessage().contains("检查手机网络"));assertTrue(e.getMessage().contains("发布页"));assertFalse(e.getMessage().contains("internal-address"));}assertEquals(2,calls[0]);
    }
}
