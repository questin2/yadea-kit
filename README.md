<div align="center">

# 雅迪车况台 · YadeaKit

**一台电动车该有的那块屏 —— 车况 / 控车 / 骑行档案 / 车机 HUD 的 Android 全栈实现**

Kotlin 2.1 · Jetpack Compose · Material 3 · 单模块 · 40 个 Kotlin 文件 / 约 11.8k 行

![Kotlin](https://img.shields.io/badge/Kotlin-2.1.0-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.12-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/minSdk-26%20%7C%20targetSdk-34-3DDC84?logo=android&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-2ea44f)

</div>

<p align="center">
  <img src="docs/screens/01-home.png" width="235" alt="车况首页">
  <img src="docs/screens/09-hud-dock.png" width="235" alt="车机 HUD 停靠态">
</p>

> 第三方车主工具，非雅迪官方产品，不含官方素材与任何登录凭据。仓库是纯源码版：默认以演示数据运行，接真车需要自己的蓝牙设备与（可选）地图 key。

---

## 这是什么

一个完整的 Android 客户端，把「电动车手机 App」和「车机屏幕」两件事一起做掉了：

- **手机端 9 个页面**：车况、控车、骑行档案、主题工坊、极客台、语音、车型适配、我的、车机投屏
- **车机端自绘 HUD**：1280×640 的停靠态 / 骑行导航态，4 套主题，手机侧渲染成 Bitmap 后推给车机
- **一套自建设计系统**：4 套主题令牌（深色科技 / 极简浅色 / 赛车运动 / 拟物机械）、组件库、图表、图标全部自绘，不依赖第三方 UI 库
- **三源自适应的数据层**：蓝牙直连 > 云端只读 > 本地演示，任意一路不可用自动降级，界面状态无缝切换

## 界面预览

<table>
  <tr>
    <td align="center"><img src="docs/screens/01-home.png" width="185"><br><sub>车况首页</sub></td>
    <td align="center"><img src="docs/screens/02-control.png" width="185"><br><sub>控车台</sub></td>
    <td align="center"><img src="docs/screens/03-trips.png" width="185"><br><sub>骑行档案</sub></td>
    <td align="center"><img src="docs/screens/04-theme.png" width="185"><br><sub>主题工坊</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screens/06-geek.png" width="185"><br><sub>极客台 · 实时字段</sub></td>
    <td align="center"><img src="docs/screens/07-voice.png" width="185"><br><sub>语音指令</sub></td>
    <td align="center"><img src="docs/screens/08-models.png" width="185"><br><sub>车型适配</sub></td>
    <td align="center"><img src="docs/screens/13-vehicles.png" width="185"><br><sub>车辆切换</sub></td>
  </tr>
</table>

<table>
  <tr>
    <td align="center"><img src="docs/screens/09-hud-dock.png" width="300"><br><sub>车机 · 停靠态（拟物机械主题）</sub></td>
    <td align="center"><img src="docs/screens/10-hud-race.png" width="300"><br><sub>车机 · 导航态（赛车运动主题）</sub></td>
  </tr>
</table>

## 技术要点

| 模块 | 做了什么 | 值得看的地方 |
|---|---|---|
| **设计系统** `core/design` | 4 套主题令牌 + 语义色 + 字号 / 圆角 / 间距刻度 | 主题不是换色而是换「材质」：同一套组件在深色、纸白、机械铜、赛车红下都成立 |
| **HUD 渲染** `hud/HudRenderer` | Canvas 全量自绘 1280×640 车机画面：时钟、车况卡、路况提示、地图、指令键 | 自适应帧率（静止 2fps / 巡航 8fps / 路口 15–20fps，按车速与画面变化量计算），JPEG 压缩后按字节统计 |
| **自绘地图** `hud/CityMap` | 把设计稿的 `map.js` 移植成 Kotlin Canvas 渲染，1280×640 坐标系 | 不接地图 SDK 也能出「像地图」的底图与轨迹，可无缝替换成真实静态地图 |
| **蓝牙链路** `core/data/BleClient` | 扫描 / 连接 / 订阅 / 认证帧序列 / 原始帧分类 / 遥测映射 | 协议以常量表组织，帧分类器可单测；断连重试与通道降级统一由仓库层裁决 |
| **数据仓库** `core/data/VehicleRepository` | 三通道合并 + 指令回执 + 车检 + 图表数据 | 单一状态源（`AppState`）驱动全部 UI；模拟源可随时接管，真机联调不怕没数据 |
| **语音** `core/voice` | 指令解析（开锁 / 找车 / 导航 / 电量）+ TTS 播报 | 解析器与引擎解耦，换识别方案不动业务 |
| **云端（可选）** `core/cloud` | 只读的账号 / 车辆 / 行程客户端，AES 网关签名 + 响应解密 | 密钥走 `BuildConfig` 注入，仓库里不放任何真实凭据 |

## 目录结构

```
yadea-kit/
├── app/src/main/java/com/yadea/kit/
│   ├── MainActivity.kt · AppViewModel.kt · ui/AppRoot.kt    # 单 Activity + Compose 导航
│   ├── core/
│   │   ├── model/        # 数据模型、通道枚举、指令表、车型库
│   │   ├── design/       # 主题令牌、主题覆盖（自定义主题包）
│   │   ├── data/         # 数据仓库、BLE 客户端、协议常量、偏好、主题包、遥测映射
│   │   ├── cloud/        # 只读云端客户端（地图 / 行程 / 账号）
│   │   ├── auth/         # 账号会话
│   │   ├── push/         # 车机推图：渲染 → 压缩 → 落盘
│   │   └── voice/        # 指令解析、语音输入、TTS
│   ├── hud/              # HudRenderer（车机画面）+ CityMap（自绘底图）
│   ├── feature/          # 9 个业务页面，一屏一文件
│   └── ui/               # 组件库（卡片 / 图表 / 图标 / 开关 / 底部导航）
└── docs/screens/         # 真机截图
```

## 快速开始

环境：JDK 17+、Android SDK（`platforms;android-35`、`build-tools;34.0.0`）。

```bash
git clone https://github.com/questin2/yadea-kit.git
cd yadea-kit

echo "sdk.dir=/path/to/android-sdk" > local.properties   # 指向你的 SDK

./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

装好后首次进入即为**演示模式**，全部页面可点，无需账号、无需车辆。

想接真实数据（可选，都需要自己准备）：

```bash
# 云端只读通道：注入自己的签名密钥；不注入则该通道整体关闭
./gradlew assembleDebug -Pyadea.cloudSecret=xxxx

# 高德 Web 服务 key：车机 HUD 用真实静态地图；不注入则用自绘底图
./gradlew assembleDebug -Pamap.key=xxxx
# 也可以在 App 内「我的 → 地图 → 高德 Web 服务」里直接填
```

## 说明与边界

- **非官方**：出发点是自己那台车的仪表太小、App 太散，做来自己用；仓库不含官方 logo、图片素材或登录凭据。
- **数据优先本地**：蓝牙直连不联网；云端通道只在你自己注入密钥后才启用，且仅做只读查询。
- **不含注入 / 破解模块**：仓库里没有 hook、没有补丁、没有第三方 App 的逆向产物。`core/data/ChannelBridge.kt` 只是一个广播契约的空实现，未接入外部模块时永远 fallback 到演示源。
- **可替换性**：地图、语音、云端三处都接口化，换服务商只改一个类。

## Roadmap

- [ ] 蓝牙协议单测补齐（帧分类器 + 遥测映射）
- [ ] HUD 帧渲染迁移到 `RenderNode`，降低每帧分配
- [ ] 骑行档案落地本地数据库，支持按周 / 月聚合
- [ ] 主题包分享（导出 zip 带预览图）

## License

[MIT](LICENSE) © 2026 邹金辉
