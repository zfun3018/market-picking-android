# 独立项目实施计划

**目标**　独立维护原生 Android 工程，交付清单金额汇总和可配置的飞书手动同步。

**设计**　沿用原生三页和示意路线。客户端使用本地缓存和待提交记录。Node 服务持有飞书凭据，使用可配置的两张表字段映射。手机通过 HTTPS 使用独立访问令牌。

1. 在 `android/app/src/test/java/com/marketflow/picking/TaskTotalsTest.java` 验证汇总。拿货按单价乘数量，退货按整笔退款，结果保留负数。旧版手工退货原字段本来填写的是整笔退款。
2. 在 `DataStore.java` 实现整数分汇总，在 `MainActivity.java` 展示三列金额。筛选和勾选仅改变显示与路线，新增退货更新金额。
3. 在 `gateway/server.test.mjs` 通过 HTTP 和模拟飞书响应验证分页、字段映射、状态回写和新增退货重试。在 `gateway/server.mjs` 实现服务，凭据通过环境变量加载。
4. 在 `FeishuSync.java` 和 `MainActivity.java` 接入手动同步。按网关与批次隔离数据，先保留本机待提交任务，再对已成功拉取的表更新缓存。Android 模拟器和本地测试服务用于联调。
5. 执行 `node --test gateway/server.test.mjs` 和 `android/gradlew.bat :app:testDebugUnitTest :app:assembleDebug`，安装 APK 检查清单。真实联调需要两张表的字段、应用权限和服务地址。
