<div align="center">
  <img src="docs/logo.png" width="132" alt="见光 (Daylit) logo"/>
  <h1>见光 · Daylit</h1>
  <p>利用碎片化时间，让相册里几张吃灰的照片<b>见光</b>一次，决定保留、移动或删除。</p><br/>
  <p>
    <img alt="platform" src="https://img.shields.io/badge/Android-7.0%2B-green"/>
    <a href="#四下载与意见反馈"><img alt="release" src="https://img.shields.io/badge/release-v3.6.2-blue"/></a>
    <img alt="lang" src="https://img.shields.io/badge/Kotlin-2.0.21-orange"/>
    <img alt="offline" src="https://img.shields.io/badge/联网-不需要-informational"/>
    <a href="LICENSE"><img alt="license" src="https://img.shields.io/badge/License-MIT-brightgreen"/></a>
  </p>
  <p><b>简体中文</b> · <a href="README_EN.md">English</a> · <a href="#四下载与意见反馈"><b>⬇️ 立即下载</b></a></p>
</div>

---

## 目录

- [目录](#目录)
- [一、界面预览](#一界面预览)
- [二、核心功能](#二核心功能)
  - [1. 整理相册，只留有用照片](#1-整理相册只留有用照片)
  - [2. 组织相册，在需要的时候更容易找到照片](#2-组织相册在需要的时候更容易找到照片)
  - [3. 其他](#3-其他)
- [三、快捷动作各系统使用指南](#三快捷动作各系统使用指南)
- [四、下载与意见反馈](#四下载与意见反馈)
- [五、权限说明](#五权限说明)
- [六、从源码构建](#六从源码构建)
- [七、技术栈与实现亮点](#七技术栈与实现亮点)
- [八、License](#八license)

## 一、界面预览

<div align="center">
  <table>
    <tr>
    <td align="center"><img src="docs/screenshots/gallary.jpg" width="175" alt="内置相册"/><br/><sub>内置相册</sub></td>
    <td align="center"><img src="docs/screenshots/亮屏整理.gif" width="175" alt="亮屏整理"/><br/><sub>亮屏整理</sub></td>
    <td align="center"><img src="docs/screenshots/快捷方式.gif" width="175" alt="快捷方式其一"/><br/><sub>快捷方式其一</sub></td>
    <td align="center"><img src="docs/screenshots/喜欢和延迟.gif" width="175" alt="喜欢和延迟处理"/><br/><sub>喜欢和延迟处理</sub></td>
    </tr>
    <tr>
    <td align="center"><img src="docs/screenshots/标签和待办.gif" width="175" alt="标签和待办"/><br/><sub>标签和待办</sub></td>
    <td align="center"><img src="docs/screenshots/待办效果.gif" width="175" alt="待办效果"/><br/><sub>待办效果</sub></td>
    <td align="center"><img src="docs/screenshots/长按定位.gif" width="175" alt="长按定位"/><br/><sub>长按定位</sub></td>
    <td align="center"><img src="docs/screenshots/附近.gif" width="175" alt="顺手整理附近"/><br/><sub>顺手整理附近</sub></td>
    </tr>
  </table>
</div>

## 二、核心功能

### 1. 整理相册，只留有用照片
- **四种整理模式**：提供「仅存量 / 增量模式·全部相册 / 增量模式·仅指定相册 / 仅增量」四种模式；
  1. 存量模式 - 随机展示所选相册中的旧照片，快速决定保留、移动或删除。
  2. 增量模式 - 每当保存新照片时尽快安排一次整理，帮助养成整理习惯。
  3. 存量模式与增量模式可以分别选中不同的相册。

- **亮屏即整理**：每次点亮屏幕解锁后弹出整理卡片，随机展示设定张数（3 / 5 / 8 / 10 / 15 / 20）的未整理照片，快速决定保留、移动、删除、拉入附近的几张图片一起整理或延迟一会儿再询问。长按删除或保留还可快速批量整理。

- **快捷主动唤起**：除亮屏解锁自动弹出外，还提供**下拉控制中心磁贴**、**长按应用图标**、**通知栏按钮**唤起方式，并对外暴露标准公开 Intent Action (`com.changakira.daylit.action.START_SESSION`) 供系统侧边栏、背面轻敲或自动化规则随时调用。

- **免打扰**：支持设置免打扰时段、临时暂停整理，并可识别系统免打扰状态。三种免打扰各自独立，任一开启即对亮屏自动弹出与各类快捷方式同时生效。

- **图片去重**：内置相册支持「完全相同（SHA-256 字节校验）」与「相似图片（感知哈希）」双模式查重，智能推荐保留高质量原图并自动跳过已上锁内容，一键批量清理重复照片。

- **长按定位**：在弹窗页面、去重列表或按标签分类的相册查看大图时，长按照片即可定位其在真实相册中的位置。

- **防误删**：可给照片、视频或整个相册上锁防误删。

### 2. 组织相册，在需要的时候更容易找到照片

- **内置轻量化相册**：应用内置相册，支持新建相册、相册自定义排序、查看照片信息、分享等常见需求，并在外部修改相册名后自动实时同步显示。
- **“喜欢”相册**：可以对照片“Like”收入“喜欢”相册中。
- **多标签与按标签分类**：支持展示全部已打标签、点击多标签组合筛选，并可在相册页右上角排序中选择「按标签……」，将照片按标签归类为虚拟相册浏览。
- **图片待办提醒**：在整理弹窗与内置相册查看大图页右侧按钮列长按铃铛呼出左半圆轮盘（10 分钟后 / 1 小时后 / 自定义时间），可附加可选注释（也可留空）；到点时弹出原有风格提醒卡片并发送系统通知，附带一次轻微震动，支持稍后提醒或长按预览图定位原图。
### 3. 其他
- **个性化与多语言**：内置八套主题颜色和多种删除时动画（**见光成尘**（默认）、**褪色沉降**、**折收吸入**、**无**），支持随系统壁纸取色、液态玻璃（关闭液态玻璃时自动降级为柔和的高斯模糊毛玻璃效果）、自定义应用背景以及**中 / 英文界面切换**。

- **完全离线**：无 `INTERNET` 权限，不上传照片、不保存副本，所有数据均留在本机。

## 三、快捷动作各系统使用指南

见光（Daylit）除了内置 **下拉控制中心磁贴**、**长按应用图标**、**通知栏按钮** 之外，还对外暴露了一个标准的公开 Android Intent Action，方便与各品牌手机自带的快捷手势、场景规则或自动化工具联动：

- **Action**：`com.changakira.daylit.action.START_SESSION`
- **组件类名（可选显式指定）**：`com.changakira.daylit/.ui.trigger.TriggerSessionActivity`

<br/>

| 系统 / 品牌                                            | 推荐入口                                                          | 配置步骤                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| ------------------------------------------------------ | ----------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **荣耀 MagicOS / 华为 HarmonyOS**                      | 智慧多窗侧边栏 / 桌面快捷图标 / 智慧场景（YOYO 建议）             | 1. **最省心**：长按桌面「见光」图标 → 拖动「立即整理」到桌面或智慧多窗侧边栏即可一键触发。<br>2. **指关节 / 场景规则**：荣耀/华为系统自带的「智慧场景」不支持直接填自定义 Intent Action，建议使用「打开应用快捷方式」选择「见光 · 立即整理」，或搭配 MacroDroid / Tasker 绑定。                                                                                                                                                                                                                         |
| **小米澎湃 OS / MIUI**                                 | 背面轻敲 / 快捷手势 / 小爱捷径                                    | 1. 设置 → 更多设置 → 快捷手势 → **背面轻敲**（轻敲两下/三下）→ 选择「打开应用」或通过桌面固定「立即整理」快捷方式触发。<br>2. 若使用「创建快捷方式 / Shortcut Maker」等工具创建指向 Action `com.changakira.daylit.action.START_SESSION` 的快捷方式，可直接绑定到侧边工具箱或悬浮球。                                                                                                                                                                                                                    |
| **OPPO ColorOS / 一加 / 真我**                         | 智能侧边栏 / 小布指令                                             | 1. 长按「见光」图标将「立即整理」固定至桌面，或在智能侧边栏中添加对应快捷方式。<br>2. 在「小布指令」中新建指令，添加执行动作 →「打开应用快捷方式」→ 选择「见光 · 立即整理」。                                                                                                                                                                                                                                                                                                                           |
| **vivo OriginOS**                                      | 原子组件 / Jovi 场景 / 快捷启动                                   | 1. 长按「见光」图标固定「立即整理」快捷方式到桌面或快捷中心。<br>2. 在「Jovi 场景 / 智慧场景」中可选择「打开快捷方式」绑定「立即整理」。                                                                                                                                                                                                                                                                                                                                                                |
| **三星 One UI**                                        | Modes & Routines（模式与日常程序） / 侧键双击 / RegiStar 背面轻敲 | 1. 安装 Good Lock 模块 **RegiStar**（背面轻敲）或 **One Hand Operation+**（边缘滑动手势），动作选择「打开快捷方式」→「见光 · 立即整理」。<br>2. 在「模式与日常程序」中也可直接绑定该快捷方式实现定时或按场景弹出。                                                                                                                                                                                                                                                                                      |
| **第三方自动化（Tasker / MacroDroid / 快捷指令工具）** | 直接发送标准 Intent（最灵活）                                     | - **Tasker**：新建任务 → `系统` → `发送意图 (Send Intent)` → `操作 (Action)` 填 `com.changakira.daylit.action.START_SESSION`，`包 (Package)` 填 `com.changakira.daylit`，`目标 (Target)` 选 **`Activity`**。<br>- **MacroDroid**：添加动作 → `应用` → `发送 Intent` → `目标` 选 **`Activity`**，`Action` 填 `com.changakira.daylit.action.START_SESSION`，`Package` 填 `com.changakira.daylit`。<br>- **ADB 调试 / 命令行测试**：<br>`adb shell am start -a com.changakira.daylit.action.START_SESSION` |

## 四、下载与意见反馈

可通过以下任一渠道下载最新签名 APK 安装：
- **GitHub Releases**：[前往下载](https://github.com/ChangAkira/Daylit/releases)
- **Gitee Releases**：[前往下载](https://gitee.com/changakira1/Daylit/releases)
- **蓝奏云**：[https://wwbql.lanzoul.com/b01jtpuwve](https://wwbql.lanzoul.com/b01jtpuwve)（密码：`c9ot`）

意见反馈可提交 [GitHub Issue](https://github.com/ChangAkira/Daylit/issues) 或加入应用交流 QQ 群：`1128458383`。

> ⭐ 如果觉得 **见光 · Daylit** 对你有帮助，欢迎点个 **Star** 支持一下！这是对我最大的鼓励。

## 五、权限说明

| 权限                                                        | 用途                                       | 说明                                          |
| ----------------------------------------------------------- | ------------------------------------------ | --------------------------------------------- |
| 读取媒体（`READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / 存储） | 读取本地相册、预览照片与视频、执行图片去重 | 必需                                          |
| 悬浮窗（`SYSTEM_ALERT_WINDOW`）                             | 亮屏时弹出整理卡片、图片待办到期时弹出卡片 | 必需                                          |
| 通知（`POST_NOTIFICATIONS`）                                | 维持后台前台服务、整理里程碑与图片待办通知 | 必需（Android 13+）                           |
| 震动（`VIBRATE`）                                           | 图片待办提醒到达时提供一次轻微触感提示     | 声明权限（仅图片待办提醒到达时轻微震动一次）  |
| 开机恢复（`RECEIVE_BOOT_COMPLETED`）                        | 设备重启后自动恢复尚未到期的图片待办提醒   | 声明权限，自动生效                            |
| 精确闹钟（`SCHEDULE_EXACT_ALARM`）                          | 确保图片待办提醒在设定时刻准时送达         | 可选（Android 12+，可在设置页或提醒弹窗授予） |
| 忽略电池优化 / 自启动                                       | 避免后台被系统清理导致亮屏不触发或提醒延迟 | 建议开启                                      |
| 所有文件访问（`MANAGE_EXTERNAL_STORAGE`）                   | 无感删除（跳过系统确认框）                 | 可选，默认关闭                                |

## 六、从源码构建

环境要求：JDK 17+、Android SDK 36、Gradle Wrapper（已内置）。

```bash
# 调试包
./gradlew assembleDebug

# 发布包（需在仓库根目录放置 keystore/photosmanager-release.jks 与 keystore.properties）
./gradlew assembleRelease
```

## 七、技术栈与实现亮点

**核心技术栈**：Kotlin 2.0.21 · Jetpack Compose (Material 3) · Room · DataStore Preferences · Coil · AGSL (`RuntimeShader` / `RenderEffect`)

- **亮屏零等待预热管线（`SessionPreloader`）**：后台与息屏阶段结合双 `ContentObserver` 媒体版本号提前完成相册对账、下一轮抽图规划，并按浮窗真实视口宽度向 Coil 内存缓存预解码相邻图片/视频首帧；亮屏解锁瞬间主线程零 I/O 直接挂载悬浮窗。
- **实时光学液态玻璃与共享模糊缓存**：Android 13+ 采用自定义 AGSL 着色器实现解析式圆角 SDF 凸透镜边缘折射、微色散与双高光菲涅尔细边，关闭或低版本时平滑降级为 `RenderEffect` 高斯模糊；底层引入按录制代数追踪的硬件预模糊缓存槽（`SharedBlurSlot`）与坐标脏检查，消除列表滚动与面板滑入动画期间的逐帧重复模糊开销。
- **分区存储保序迁移与标签指纹自愈**：遵循 Android Scoped Storage，优先通过 `MediaStore` `RELATIVE_PATH` 原地更新路径，在旧机型或跨路径兜底回退时按原始时间戳保序迁移并支持失败回滚，同时原子同步标签、喜欢、上锁、延迟与待办提醒等全部 URI 绑定状态；标签数据纯本地存储于 Room 并附带轻量文件指纹，外部移动或改名后可自动对账自愈，绝不篡改原图 EXIF。
- **两阶段本地查重引擎**：「完全相同」模式先通过文件大小哈希桶 O(N) 过滤孤立项，仅对同大小候选流式计算 `SHA-256`，大幅减少磁盘读取；「相似图片」模式缩放采样计算 64 位差值感知哈希（`dHash`）并按汉明距离聚类。
- **主动磁贴与单服务轻量常驻**：控制中心磁贴采用 `ACTIVE_TILE` 标准主动模式，规避部分定制系统下拉面板反复被动绑定引发的 5 秒重连超时；全应用仅保留单一 `specialUse` 前台服务统一托管亮屏监听与媒体增量追踪。

## 八、License

本项目基于 [MIT License](LICENSE) 开源。
