# 参与开发

先阅读README、飞书配置教程与发布说明。建议使用Java17和Android SDK35，沿用原生Java Views架构。功能改动应覆盖本机数据、离线、清单聚合和手动同步语义。

提交前运行：

```sh
cd android
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Windows使用gradlew.bat。测试使用模拟API，不需要真实飞书凭据。不要向测试中加入真实表格标识、App Secret或个人数据，不要通过创建垃圾飞书记录验证写权限。

报告问题时描述预期行为、实际行为、复现步骤、Android/App版本和脱敏错误码。提供截图前遮盖业务信息。不要上传本机配置、Keystore或.env。

提交PR请说明用户行为变化、验证结果和未验证范围。更改字段契约、数据隔离、提交防重或签名/更新渠道前先说明兼容性影响。贡献按仓库MIT许可提供。
