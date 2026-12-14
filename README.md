# AnimeFlowTV

原生 **Kotlin + Jetpack Compose for TV** 开发的 Android TV 客户端，基于开源项目 [openAnimeFlow/AnimeFlow](https://github.com/openAnimeFlow/AnimeFlow) 的全量功能与 API 协议独立重写，面向客厅 10-foot 大屏与纯遥控器盲操场景设计。

## 核心特性

- **10-Foot 暗色影院交互**：`androidx.tv:tv-material` + 标准 Compose Foundation 1.8+（`focusRestorer` / `focusGroup`），全局 Overscan 安全边距、长按确认键、防丢焦与统一返回栈治理。
- **完整发现与追番体系**：首页 Hero Carousel 轮播与泳道、新番时间表、多维排行榜、遥控器网格软键盘搜索、`trace.moe` 截图识番、影院级详情页（评分分布/角色声优/评论/关联推荐）。
- **双播放内核与 GPU 超分**：Media3 (ExoPlayer) + libmpv 进阶引擎，内置原版 **AMD FSR 1.0** 与 **Anime4K**（CNN S / Fast / HQ）GLSL 着色器管线；支持 3 秒防抖记忆、90%/2 分钟自动标记已看。
- **高帧率弹幕与 AI 避让**：聚合弹弹Play / Bilibili / Gamer 弹幕源，内置简繁转换与 LiteRT 人物面部避让遮罩。
- **局域网手机扫码协同**：内置 Ktor CIO 服务（`:8989`）与自适应网页端，手机扫码即可输入搜索词、上传 `trace.moe` 截图、发送弹幕与导入规则。
- **Bangumi 生态与社区实时同看**：Bangumi OAuth 大屏扫码轮询登录、双向收藏同步与冲突裁决弹窗、SSE 实时在线人数（含离开 10 秒延迟退订与 60 秒心跳）、高清壁纸屏保与离线缓存管理。

## 模块架构（21 个 Gradle 模块）

- `:app` — TV 壳层导航、Leanback 清单、ABI 打包（`arm64-v8a` / `armeabi-v7a`）、`BuildConfig` 密钥注入
- `:core:*` — `model`、`network`（签名拦截/DoH/ECH/优选 IP/SSE）、`database`（Room + DataStore）、`scraper`（XPath/JSONPath + 无头 WebView 嗅探）、`player`、`danmaku`、`companion`、`ui`
- `:feature:*` — `home`、`schedule`、`ranking`、`search`、`detail`、`player`、`sources`、`profile`、`community`、`wallpaper`、`downloads`、`settings`

## 构建与密钥配置

1. 在项目根目录创建 `local.properties`（或配置环境变量）以注入签名密钥：
   ```properties
   ANIME_FLOW_APP_ID=your_app_id
   ANIME_FLOW_SECRET=your_secret
   ```
2. 执行构建与单元测试：
   ```bash
   ./gradlew assembleDebug testDebugUnitTest
   ```

## 开源协议

本项目遵循原项目 [openAnimeFlow/AnimeFlow](https://github.com/openAnimeFlow/AnimeFlow) 的 **GNU Affero General Public License v3.0 (AGPL-3.0)** 开源协议，完整协议文本见 [LICENSE](LICENSE)。
