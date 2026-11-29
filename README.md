<div align="center">
  <img src="docs/logo.png" width="140" alt="PhotosManager logo"/>
  <h1>PhotosManagerNext</h1>
  <p>利用每次解锁亮屏的碎片时间，顺手清理与归类相册。</p>
  <p>
    <img alt="platform" src="https://img.shields.io/badge/Android-7.0%2B-green"/>
    <img alt="release" src="https://img.shields.io/badge/release-v1.15-blue"/>
    <img alt="lang" src="https://img.shields.io/badge/Kotlin-2.0.21-orange"/>
    <img alt="offline" src="https://img.shields.io/badge/联网-不需要-informational"/>
    <a href="LICENSE"><img alt="license" src="https://img.shields.io/badge/License-MIT-brightgreen"/></a>
  </p>
</div>

---

## 核心功能

- **亮屏即整理**：每次点亮屏幕弹出底部整理卡片，随机展示设定张数（3 / 5 / 8 / 10 / 15 / 20）的未整理照片，支持左右滑动切换与顶部下拉关闭。
- **四种快捷决策**：**保留**（跳过）、**移动**（归类到已有相册或直接新建相册，最近常用目标置顶）、**附近**（拉入拍摄时间相邻的照片一起筛选）、**删除**（标记待删）。
- **批量确认与断点续整理**：本轮结束后在确认页汇总待移动与待删除项，支持逐张反选后交给系统执行；中途关闭或熄屏自动保留当前进度。
- **低打扰定制**：支持免打扰时段、五套主题配色（米白 / 青灰 / 陶土 / 靛蓝 / 石墨，跟随系统深浅色）、相册长按插旗记号，以及可选的「无感删除」（跳过系统确认弹窗）。
- **完全离线**：无 `INTERNET` 权限，不上传照片、不保存副本，所有数据均留在本机。

## 安装

前往 [Releases](../../releases) 下载最新签名 APK 安装即可。本仓库发布包使用与原版 `PhotosManager` 一致的发布签名密钥（SHA-256：`A0:3F:3E:E2:46:FB:8B:C3:56:A0:03:E8:1E:14:28:AA:B9:56:86:A3:1C:3A:80:B4:47:38:8F:72:6D:B3:ED:F4`），支持直接覆盖升级。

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
