# 麻麻乐 · MaMaLe

一部手机管理一桌四人的离线麻将积分。当前版本 **0.1.1，离线试用**。Android 13（API 33）及以上。数据保存在本机，应用无联网权限，无导入导出。卸载或清除数据会丢失记录。

## 第一次使用

1. 进入「记分 → 开始一场」，按逆时针依次新增或选择四位牌友，点击头像可调整座次。
2. 指定首庄，核对玩法和底分。创建场次后手动开始第一局。
3. 杠牌立即记录。胡牌时选赢家、支付方式及番型。一炮多响先指定点炮者，再追加赢家。核对后确认。
4. 流局保留杠分，取消本局撤回杠分。记错可从「全部明细 → 更正」修正。确认结算后场次永久锁定，可在历史中查看转账方案。

## 工程入口

- [工程结构与维护](specs/engineering.md)
- [首版需求](specs/README.md) · [计分规格](specs/scoring.md) · [验收用例](specs/acceptance.md)
- [信息架构与页面规划](specs/information-architecture.md) · [设计规范](specs/visual-style.md) · [图形资源](specs/assets.md)
- [后续开发约定](AGENTS.md)

用 Android Studio 打开包含 settings.gradle.kts 的根目录。使用 Android Studio 的 JBR，安装 SDK 37。首次构建需要下载依赖。Windows PowerShell 下运行：

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
# 使用独立的空白测试模拟器
.\gradlew.bat connectedDebugAndroidTest
```

调试包生成于 `app/build/outputs/apk/debug/app-debug.apk`。包名沿用模板 `com.example.mamale`。目前尚未配置正式签名，长期使用前先确定包名和签名，避免无法覆盖升级。
