package com.marketflow.picking;
import org.junit.Test;
import org.json.*;
import java.net.*;
import static org.junit.Assert.*;

public class FeishuDiagnosticsTest {
    @Test public void missingScopeExplainsExactScopeAndPublishingSteps() {
        String text=FeishuClient.errorText(99991672);assertTrue(text.contains("bitable:app"));assertTrue(text.contains("wiki:wiki:readonly"));assertTrue(text.contains("发布"));assertTrue(text.contains("99991672"));
    }
    @Test public void advancedPermissionExplainsDocumentApplicationAndManagementPermission() {
        String text=FeishuClient.errorText(1254302);assertTrue(text.contains("添加文档应用"));assertTrue(text.contains("可管理"));assertTrue(text.contains("高级权限"));
    }
    @Test public void wikiErrorsExposeStageButDoNotEchoPathOrCredentials() {
        FeishuClient.ApiError e=new FeishuClient.ApiError(131006,"/wiki/v2/spaces/get_node?token=private-document-token");
        assertTrue(e.getMessage().contains("知识库链接解析"));assertTrue(e.getMessage().contains("节点阅读权限"));assertFalse(e.getMessage().contains("private-document-token"));
    }
    @Test public void fieldMismatchNamesExpectedFieldAndType() throws Exception {
        FeishuClientTest.Fake fake=new FeishuClientTest().new Fake(){@Override public JSONObject send(String path,String method,String token,JSONObject body)throws Exception{
            JSONObject result=super.send(path,method,token,body);if(path.contains("/fields"))result.getJSONObject("data").getJSONArray("items").getJSONObject(0).put("type",2);return result;
        }};
        try{new FeishuClient("cli_test","test-secret-123",fake).resolve("https://tenant.feishu.cn/base/baseA?table=tblA&view=vewA");fail();}catch(java.io.IOException e){assertTrue(e.getMessage().contains("档口号"));assertTrue(e.getMessage().contains("文本"));assertTrue(e.getMessage().contains("原清单保留"));}
    }
    @Test public void networkAndUnknownErrorsDoNotClaimOneUnprovenCause() {
        assertTrue(FeishuClient.safeMessage(new UnknownHostException("private-host")).contains("网络"));assertFalse(FeishuClient.safeMessage(new UnknownHostException("private-host")).contains("private-host"));
        assertTrue(FeishuClient.errorText(987654).contains("987654"));assertTrue(FeishuClient.errorText(987654).contains("不要发送 App Secret"));
    }
}
