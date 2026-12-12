<div align="center">
  <img src="docs/logo.png" width="132" alt="见光 (Daylit) logo"/>
  <h1>见光 · Daylit</h1>
  <p>每次点亮屏幕，让相册里几张吃灰的照片<b>见光</b>一次，顺手决定留、移、删。无网络权限，照片不出设备。</p>
  <p>
    <img alt="platform" src="https://img.shields.io/badge/Android-7.0%2B-green"/>
    <img alt="release" src="https://img.shields.io/badge/release-v3.2-blue"/>
    <img alt="lang" src="https://img.shields.io/badge/Kotlin-2.0.21-orange"/>
    <img alt="offline" src="https://img.shields.io/badge/联网-不需要-informational"/>
    <a href="LICENSE"><img alt="license" src="https://img.shields.io/badge/License-MIT-brightgreen"/></a>
  </p>
</div>

---

## 界面预览

<div align="center">
  <table>
    <tr>
      <td align="center"><img src="docs/screenshots/floating.jpg" width="200" alt="亮屏浮层整理"/><br/><sub>亮屏浮层</sub></td>
      <td align="center"><img src="docs/screenshots/confirm.jpg" width="200" alt="确认整理"/><br/><sub>确认整理</sub></td>
      <td align="center"><img src="docs/screenshots/settings.jpg" width="200" alt="个性设置"/><br/><sub>个性设置</sub></td>
      <td align="center"><img src="docs/screenshots/home.jpg" width="200" alt="应用主页"/><br/><sub>应用主页</sub></td>
    </tr>
  </table>
</div>

## 核心功能

- **四种整理模式与延迟处理（v3.1 升级）**：设置顶部提供「仅存量 / 增量模式·全部相册 / 增量模式·仅指定相册 / 仅增量」单选并在首页状态栏实时展示；弹窗页新增时钟倒流「延迟处理」按钮与倒流动画，可按轮数（1/3/5/7/10/15 轮）、天数（1/3/5/7/10/15 天）或随缘年限推迟处理。
- **亮屏即整理 & 随时主动唤起**：除亮屏解锁自动弹出外，还提供**下拉控制中心快捷磁贴**、**长按应用图标/可固定桌面快捷方式**、**常驻通知栏「立刻整理」按钮**，并对外暴露标准公开 Intent Action (`com.changakira.daylit.action.START_SESSION`) 供系统侧边栏、背面轻敲或自动化规则随时调用（手动唤起自动跳过免打扰拦截）。
- **亮屏即整理**：每次点亮屏幕解锁后弹出底部整理卡片，随机展示设定张数（3 / 5 / 8 / 10 / 15 / 20）的未整理照片，支持左右滑动切图、双指捏合或快速双击放大查看细节，以及顶部与照片顶缘阻尼下拉关闭。
- **四种快捷决策**：**保留**、**移动**（归类到已有相册或直接新建相册，置顶最多 7 个最近相册并支持按名称搜索）、**附近**（拉入当前照片前后的相邻照片并统一追加到后面顺畅继续筛选）、**删除**（标记待删）。
- **长按定位与内置轻量相册浏览层**：在弹窗页面长按照片呈现主题色亮线扫描光效，完成后在独立任务栈中直达该照片的全屏大图（自适应深浅色画布、低饱和度主题色顶栏，支持左右滑看、缩放、分享、喜欢、信息页「设置为…」设为壁纸、移动/删除及一键跳转系统相册）；按返回键依次退回「所在相册网格（定位高亮跳动提示、相册重命名与自定义封面、长按单选及滑动批量喜欢/移动/删除）」→「全部相册列表（置顶特殊「喜欢」相册、右上角新建相册、搜索与按最近更新/数量/名称/自定义顺序排列）」→ 直接回到原本正在使用的应用，同时暂停保留本轮未完成队列与已标记项留待下次继续。
- **批量确认与断点续整理**：本轮结束后在确认页汇总待移动与待删除项，支持逐张反选后交给系统执行，并累计统计移动与删除总数（每满 50 张发送喜报提醒）；中途关闭或熄屏自动保留当前进度。
- **液态玻璃 & 无震动删除动效**：默认开启莫奈低饱和度「液态玻璃」质感（Android 12+ 弹窗支持原生跨窗实时模糊与微光细边，可在设置页一键开关）；删除照片时提供三种无震动解压动效可选：**见光成尘**（默认）、**褪色沉降**、**折收吸入**。
- **低打扰定制**：支持应用内免打扰时段与系统免打扰独立联动（任一开启即暂停弹窗）、六套莫奈低饱和度多色卡主题（睡莲青雾 / 塞纳晨雾 / 吉维尼紫藤 / 晨曦麦草 / 花园鼠尾草 / 日落蔷薇，跟随系统深浅色）、首页集成服务开关与更新说明、相册长按插旗记号，以及可选的「无感删除」。
- **完全离线**：无 `INTERNET` 权限，不上传照片、不保存副本，所有数据均留在本机。

## 立即整理快捷动作（各系统调用指南）

见光（Daylit）除了内置 **下拉控制中心磁贴**、**长按应用图标 / 可固定桌面快捷方式**、**常驻通知栏「立刻整理」按钮** 之外，还对外暴露了一个标准的公开 Android Intent Action，方便与各品牌手机自带的快捷手势、场景规则或自动化工具联动：

- **Action**：`com.changakira.daylit.action.START_SESSION`
- **组件类名（可选显式指定）**：`com.changakira.daylit/.ui.trigger.TriggerSessionActivity`
- **说明**：通过该动作主动唤起时，会**自动跳过免打扰时段拦截**，直接弹出整理卡片；调用前请确保已在应用内授予读取照片与悬浮窗权限。

### 常见手机系统配置方式

| 系统 / 品牌 | 推荐入口 | 配置步骤 |
| --- | --- | --- |
| **荣耀 MagicOS / 华为 HarmonyOS** | 智慧多窗侧边栏 / 桌面快捷图标 / 智慧场景（YOYO 建议） | 1. **最省心**：长按桌面「见光」图标 → 拖动「立即整理」到桌面或智慧多窗侧边栏即可一键触发。<br>2. **指关节 / 场景规则**：荣耀/华为系统自带的「智慧场景」不支持直接填自定义 Intent Action，建议使用「打开应用快捷方式」选择「见光 · 立即整理」，或搭配 MacroDroid / Tasker 绑定。 |
| **小米澎湃 OS / MIUI** | 背面轻敲 / 快捷手势 / 小爱捷径 | 1. 设置 → 更多设置 → 快捷手势 → **背面轻敲**（轻敲两下/三下）→ 选择「打开应用」或通过桌面固定「立即整理」快捷方式触发。<br>2. 若使用「创建快捷方式 / Shortcut Maker」等工具创建指向 Action `com.changakira.daylit.action.START_SESSION` 的快捷方式，可直接绑定到侧边工具箱或悬浮球。 |
| **OPPO ColorOS / 一加 / 真我** | 智能侧边栏 / 小布指令 | 1. 长按「见光」图标将「立即整理」固定至桌面，或在智能侧边栏中添加对应快捷方式。<br>2. 在「小布指令」中新建指令，添加执行动作 →「打开应用快捷方式」→ 选择「见光 · 立即整理」。 |
| **vivo OriginOS** | 原子组件 / Jovi 场景 / 快捷启动 | 1. 长按「见光」图标固定「立即整理」快捷方式到桌面或快捷中心。<br>2. 在「Jovi 场景 / 智慧场景」中可选择「打开快捷方式」绑定「立即整理」。 |
| **三星 One UI** | Modes & Routines（模式与日常程序） / 侧键双击 / RegiStar 背面轻敲 | 1. 安装 Good Lock 模块 **RegiStar**（背面轻敲）或 **One Hand Operation+**（边缘滑动手势），动作选择「打开快捷方式」→「见光 · 立即整理」。<br>2. 在「模式与日常程序」中也可直接绑定该快捷方式实现定时或按场景弹出。 |
| **第三方自动化（Tasker / MacroDroid / 快捷指令工具）** | 直接发送标准 Intent（最灵活） | - **Tasker**：新建任务 → `系统` → `发送意图 (Send Intent)` → `操作 (Action)` 填 `com.changakira.daylit.action.START_SESSION`，`包 (Package)` 填 `com.changakira.daylit`，`目标 (Target)` 选 **`Activity`**。<br>- **MacroDroid**：添加动作 → `应用` → `发送 Intent` → `目标` 选 **`Activity`**，`Action` 填 `com.changakira.daylit.action.START_SESSION`，`Package` 填 `com.changakira.daylit`。<br>- **ADB 调试 / 命令行测试**：<br>`adb shell am start -a com.changakira.daylit.action.START_SESSION` |

## 安装

前往 [Releases](../../releases) 下载最新签名 APK 安装即可。本仓库发布包使用包名 `com.changakira.daylit` 与固定发布签名密钥（SHA-256：`A0:3F:3E:E2:46:FB:8B:C3:56:A0:03:E8:1E:14:28:AA:B9:56:86:A3:1C:3A:80:B4:47:38:8F:72:6D:B3:ED:F4`）。若此前安装过旧包名 `com.example.photosmanager` 版本，两者会独立安装，确认无误后可直接卸载旧版。

## 权限说明

| 权限 | 用途 | 说明 |
| --- | --- | --- |
| 读取照片（`READ_MEDIA_IMAGES` / 存储权限） | 读取相册与预览照片 | 必需 |
| 悬浮窗（`SYSTEM_ALERT_WINDOW`） | 亮屏时弹出整理卡片 | 必需 |
| 通知（`POST_NOTIFICATIONS`） | 维持后台前台服务与整理里程碑提醒 | 必需（Android 13+） |
| 忽略电池优化 / 自启动 | 避免后台被系统清理导致亮屏不触发 | 建议开启 |
| 所有文件访问（`MANAGE_EXTERNAL_STORAGE`） | 无感删除（跳过系统确认框） | 可选，默认关闭 |

## 从源码构建

环境要求：JDK 17+、Android SDK 36、Gradle Wrapper（已内置）。

```bash
# 调试包
./gradlew assembleDebug

# 发布包（需在仓库根目录放置 keystore/photosmanager-release.jks 与 keystore.properties）
./gradlew assembleRelease
```

## 技术栈

Kotlin 2.0.21 · Jetpack Compose (Material 3) · Room · DataStore Preferences · Coil

## License

本项目基于 [MIT License](LICENSE) 开源。
