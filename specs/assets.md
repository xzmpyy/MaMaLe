# 麻麻乐 · 内置图形资源

资源在 `app/src/main/res/drawable/`，均为本地 Android VectorDrawable XML。预览图只用于查阅。图标用于表达业务概念，具体入口与页面布局后续确定。

## P01 · 30 个预置头像

### 01–15 · 彩色圆脸

![头像编号与名称](avatars.png)

| 名称 | Android 资源 | 名称 | Android 资源 | 名称 | Android 资源 |
|---|---|---|---|---|---|
| 柠檬海 | `avatar_01` | 橘子汽水 | `avatar_02` | 蓝莓眼镜 | `avatar_03` |
| 蜜桃双辫 | `avatar_04` | 薄荷胡子 | `avatar_05` | 樱桃发带 | `avatar_06` |
| 靛蓝夜 | `avatar_07` | 布丁卷 | `avatar_08` | 青柠雀斑 | `avatar_09` |
| 焦糖大叔 | `avatar_10` | 海盐贝雷 | `avatar_11` | 葡萄蝴蝶结 | `avatar_12` |
| 夕阳墨镜 | `avatar_13` | 银杏奶奶 | `avatar_14` | 松绿小卷 | `avatar_15` |

### 16–30 · 外号头像

![外号头像](avatars_extra.png)

| 名称 | Android 资源 | 名称 | Android 资源 | 名称 | Android 资源 |
|---|---|---|---|---|---|
| 湖人科比 | `avatar_16` | 哈利波特 | `avatar_17` | 蝙蝠侠 | `avatar_18` |
| 超人 | `avatar_19` | 宇智波鼬 | `avatar_20` | 孙悟空 | `avatar_21` |
| 哪吒 | `avatar_22` | 包青天 | `avatar_23` | 关羽 | `avatar_24` |
| 超级赛亚人 | `avatar_25` | 蜘蛛侠 | `avatar_26` | 马里奥 | `avatar_27` |
| 路飞 | `avatar_28` | 水冰月 | `avatar_29` | 哆啦A梦 | `avatar_30` |

- 原始尺寸 48 dp，透明圆角外缘。使用时保留原色，不应用主题着色。XML 示例为 `android:src="@drawable/avatar_01"`。使用 Compose 时可用 Image 加载 painterResource。
- 玩家资料保存稳定键，例如 `avatar_01`，在代码中显式映射到 `R.drawable.avatar_01`。避免存储编译生成的整数资源 ID。后续新增头像从 31 起编号，保留已有键。
- 仅使用内置头像。历史场次跟随玩家当前昵称和头像。头像旁已有昵称时无需重复朗读。

## 应用启动图标 · MaMaLe 六饼

系统图标外轮廓就是麻将牌外轮廓。象牙白牌面铺满顶边与两侧，底部仅露出米色倒角、绿色牌背与深绿阴影。保留红、蓝、绿三行 Ma / Ma / Le，单色主题用六个镂空字母圆点。禁止另加内框或外底板。

验收时检查圆角矩形、圆形与单色遮罩，六枚字母完整，底部厚度可见。同步更新自适应矢量资源和 mdpi 至 xxxhdpi 的普通、圆形 PNG。

## P01、P02、P03、S01 · 36 个功能图标

![图标名称对照](icons.png)

| 名称 | Android 资源 | 名称 | Android 资源 | 名称 | Android 资源 |
|---|---|---|---|---|---|
| 玩家 | `ic_mml_players` | 新增玩家 | `ic_mml_player_add` | 头像 | `ic_mml_avatar` |
| 归档 | `ic_mml_archive` | 恢复 | `ic_mml_restore` | 个人统计 | `ic_mml_stats` |
| 场次 | `ic_mml_session` | 座次 | `ic_mml_seating` | 庄家 | `ic_mml_dealer` |
| 逆时针轮庄 | `ic_mml_rotate` | 开始一局 | `ic_mml_start` | 底分 | `ic_mml_base` |
| 自摸 | `ic_mml_self_draw` | 点炮 | `ic_mml_discard` | 胡牌 | `ic_mml_win` |
| 流局 | `ic_mml_draw` | 门清 | `ic_mml_closed_hand` | 倍率 | `ic_mml_multiplier` |
| 明杠 | `ic_mml_open_kong` | 暗杠 | `ic_mml_hidden_kong` | 补杠 | `ic_mml_added_kong` |
| 规则 | `ic_mml_rules` | 历史 | `ic_mml_history` | 结算 | `ic_mml_settle` |
| 计分明细 | `ic_mml_details` | 新增 | `ic_mml_add` | 编辑 | `ic_mml_edit` |
| 删除 | `ic_mml_delete` | 取消 | `ic_mml_cancel` | 确认 | `ic_mml_confirm` |
| 已锁定 | `ic_mml_locked` | 按场次排序 | `ic_mml_sort` | 倍率封顶 | `ic_mml_limit` |
| 积分 | `ic_mml_score` | 规则快照 | `ic_mml_snapshot` | 结束场次 | `ic_mml_end` |

- 默认 24 dp，线宽 1.8，圆端点和圆连接。按[主题色规范](visual-style.md)使用前景色或品牌色着色，深色模式也要指定对应色值。
- 例如 XML 引用 `@drawable/ic_mml_dealer`，Kotlin 引用 `R.drawable.ic_mml_dealer`。图标用于操作时提供中文无障碍名称。
- 自摸用向下的箭头表示摸入，点炮用向右的箭头表示打出。明杠、暗杠和补杠共用牌组轮廓，分别用横线、闭眼和加号区分。涉及计分时同时标注文字，避免误读。
