# 麻麻乐 · MaMaLe

一部手机记录一桌麻将。持机人维护本地玩家、组织场次、记录对局，选择胡牌类型后由应用计算每个人的积分变化。无需账号或网络。

**当前阶段**　需求规格 v0.1 与 Android Studio 初始工程。尚无可启动界面，计分玩法待定。

- [从规格索引开始](specs/README.md) · 查看已确认需求、待定规则和迭代顺序
- [开发约定](AGENTS.md) · 后续修改与验证流程

## 打开工程

用 Android Studio 打开包含 `settings.gradle.kts` 的仓库根目录，完成 Gradle 同步。当前模板使用 Kotlin、单模块 `:app`、最低 API 33、编译 API 37。首次配置构建环境可能需要下载依赖。应用运行时应完全离线。

在 Windows PowerShell 下运行 `.\gradlew.bat testDebugUnitTest assembleDebug` 可检查单元测试和调试包构建。当前仅有模板测试。
