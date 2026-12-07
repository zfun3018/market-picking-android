# 档口跑单 · Android

[下载最新版 APK](https://github.com/zfun3018/market-picking-android/releases/latest) · [飞书配置教程](docs/飞书配置教程.md) · [报告问题](https://github.com/zfun3018/market-picking-android/issues)

一款供个人使用的原生Android竖屏应用，把飞书多维表格里的拿货、退货任务整理为市场节点地图和按档口分组的清单。Android 6.0及以上，无需电脑网关。

## 安装和更新

从Releases下载 **MarketPicking.apk**。已有官方旧版直接覆盖安装，可保留本机配置、勾选和未提交退货。请不要先卸载。新用户进入“设置 → 飞书直连”配置自己的表格链接、App ID和App Secret。

App内“设置 → 检查更新”读取GitHub最新稳定版本，确认后浏览器下载，再由Android系统确认安装。不会静默安装。手机无法访问GitHub时可在可访问网络上从发布页下载安装包。更新必须签名一致，自行构建通常不能覆盖官方包。

## 功能

- **导航**：抽象散点节点、曲线连接；拖动白色“我”圆点作为起点，先连接最近待办档口。拖背景平移地图，双指缩放。
- **楼层**：1F、2F、其他独立显示；编号不匹配的档口保留原文归入“其他”。红色角标为未完成拿与退的件数之和，为0隐藏。
- **清单**：按完整档口号分组，20328、20328.1、20328.2分开；同商品全文同方向合并数量，保留原记录及价格；每行突出显示数量。
- **结算**：拿货金额、退货金额、应付金额按档口统计，勾选完成不扣减金额。
- **退货**：手机新增退货先存本机，手动提交到同一飞书数据表；持久提交日志和client_token减少重复写入风险。未知写入结果需先核对飞书。
- **飞书直连**：手动刷新，离线可查清单、勾选、录入；错误显示失败步骤、错误码和修复方法，一键打开离线教程。

地图显示相对位置，不是室内真实可通行路线；无GPS、无自动同步、无多人协同。无法识别的档口坐标仅为示意。

## 飞书配置

详细步骤见 **[飞书多维表格配置教程](docs/飞书配置教程.md)**，手机内也有离线版。

| 字段 | 类型 |
| --- | --- |
| 档口号 | 文本 |
| 商品信息 | 文本，包含名称/款号、颜色、尺码 |
| 数量 | 数字，正整数 |
| 单价 | 数字/货币，单件成本价，最多两位小数 |
| 拿/退 | 单选：拿货、退货 |

推荐应用身份权限：**bitable:app**；Wiki链接额外开通 **wiki:wiki:readonly**。开放平台添加权限后须发布应用版本并完成审批；还要用文档所有者账号在目标多维表格 **右上角 … → 更多 → 添加文档应用** 中添加自己的应用并授予资源权限。高级权限报1254302时按官方要求授予可管理权限。

支持包含table和view的/wiki/、/base/完整地址，不支持/share/base/view/分享短链。仅有网址或只勾选API权限不能获得目标文档访问权。

软件和仓库不包含任何人的App Secret、业务配置或真实数据。Secret通过Android Keystore加密保存在当前手机，更新检查不发送飞书凭据。详细边界见[安全与隐私](SECURITY.md)。

## 构建和验证

依赖Java17、Android SDK35，Gradle Wrapper已包含。Android Studio打开android目录即可。命令行：

    cd android
    ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug

Windows使用gradlew.bat。debug APK位于android/app/build/outputs/apk/debug/app-debug.apk。单测不需要真实飞书凭据。正式发布需维护者私有签名配置，见[发布与更新](docs/发布与更新.md)。

目录：android为当前应用；gateway和start-gateway.ps1仅保留历史网关实现，当前App不依赖它们；docs包含教程、设计和验证记录。

GitHub Actions在main/PR运行检查，版本标签触发使用私密签名Secrets的发布。公开历史从经过脱敏的开源版本开始，本机早期开发历史未公开。

## 参与和许可

[贡献说明](CONTRIBUTING.md) · [安全报告](SECURITY.md) · [MIT许可](LICENSE) · [第三方声明](NOTICE)

反馈问题时提供App/Android版本、失败步骤和错误码；不要上传App Secret、access_token、本机缓存、签名密钥或完整业务数据。实体机适配欢迎反馈。
