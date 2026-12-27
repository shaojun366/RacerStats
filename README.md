<img src="docs/brand/red-arc.png" alt="赤弧，赛道弧线与转速指针" width="88" align="left">

# 赤弧 RED ARC

用手机 GPS 录制赛道、自动记圈和回顾成绩。通过 ELM327 和标准 OBD-II 接口查看车辆实时数据。

Kotlin · XML / ViewBinding · ViewModel · Room · Hilt · Google Maps

[ELM327 车况](docs/ghibli-elm327.md) · [Maps / GPS 接入](docs/maps-gps-integration.md) · [完整界面预览](docs/preview.md) · [自动计时规则](docs/automatic-timing.md) · [构建检查](https://github.com/shaojun366/RacerStats/actions/workflows/android.yml)

## 通用仪表与配色

| 车况演示 | 连接引导 | 配色预览 |
| --- | --- | --- |
| <img src="docs/screenshots/obd-portrait.png" alt="分段转速条、实时车速和峰值" width="260"> | <img src="docs/screenshots/obd-connect.png" alt="经典蓝牙配对提示、BLE 和 Wi-Fi 入口" width="260"> | <img src="docs/screenshots/skins.png" alt="四套仪表配色的预览" width="260"> |

<img src="docs/screenshots/obd-landscape.png" alt="横屏车况演示，左侧转速和车速，右侧为发动机数据" width="810">

- 在 **车况** 页点「演示」即可离线试用。转速条下方的短线指示本次最高转速。车速、转速和压力各有峰值，点「重置峰值」从当前读数重新统计。
- 在 **设置** 中预览熔岩红、脉冲紫、冰川蓝和夜赛黑金。配色应用到实时、赛道、回顾和车况四页，重启后保留。
- 1.2 取消了手动选车。2015 款 Ghibli、911（992）和其他兼容车辆共用一套界面。每次连接都重新查询车载电脑支持的项目。上图为模拟读数，实际可用项目取决于车辆与适配器。

新装默认熔岩红，从 1.1 升级会沿用原来的色系。仓库名仍为 RacerStats，Android 应用 ID 仍为 `com.example.racerstats`。使用同一签名覆盖升级可以保留赛道和圈速，无需卸载旧版。

## 赛道计时预览

| 实时计时 | 本地计时线预览 | 圈速回顾 |
| --- | --- | --- |
| <img src="docs/screenshots/automatic-live.png" alt="自动计时与实时仪表盘" width="260"> | <img src="docs/screenshots/track-local-gates.png" alt="分段轨迹和生成的起终点线" width="260"> | <img src="docs/screenshots/automatic-review.png" alt="按赛道筛选的圈速历史" width="260"> |

截图来自 Android 模拟器实际运行，赛道与成绩均为合成测试数据。未配置 Maps Key 的页面使用本地轨迹示意。更多页面见[项目预览](docs/preview.md)。

## 已实现

- **自动与手动计时**　选择已保存赛道后自动检测过线。闭合赛道连续记圈，独立起终点按次记录。也可使用手动开始、暂停、过线与结束。
- **ELM327 车况**　支持经典蓝牙、BLE 和 Wi-Fi 适配器。横竖屏均可查看车速、转速、节气门、发动机负荷、温度、点火提前角、进气流量和电压。根据歧管压力和大气压估算增压，缺少大气压时显示歧管绝压。
- **实时仪表盘**　显示当前圈、Delta、预测用时、GPS 速度、最高速度、实际更新频率、卫星与定位精度。没有有效参考圈时显示占位符。
- **赛道录制与管理** 支持分段录制、保存、查看、编辑与删除。暂停和定位中断期间不连线、不计里程。未配置底图时可根据 GPS 轨迹生成计时线并预览。
- **成绩回顾**　保存最近 500 条成绩，按赛道或手动模式筛选。各赛道独立计算最佳成绩，筛选后的清空仅影响当前范围。

## 快速构建

需要 **JDK 17**、**Android SDK 34** 和 **Build Tools 34**。最低运行版本为 **Android 8.0 / API 26**。

```sh
git clone https://github.com/shaojun366/RacerStats.git
cd RacerStats
./gradlew assembleDebug
```

Windows 使用 `gradlew.bat`。通过 `JAVA_HOME` 或 Android Studio 的 Gradle JDK 设置选择 JDK 17，通过 `ANDROID_HOME` 或本地 `local.properties` 的 `sdk.dir` 指定 SDK。

APK 默认输出到 `app/build/outputs/apk/debug/app-debug.apk`。也可在成功的 [GitHub Actions](https://github.com/shaojun366/RacerStats/actions/workflows/android.yml) 运行中下载构建产物。CI 默认不注入地图密钥。

### 配置地图

在 Google Cloud 中启用 **Maps SDK for Android** 并配置受限密钥，随后在个人的 `~/.gradle/gradle.properties` 添加以下配置。

```properties
MAPS_API_KEY=your_key_here
```

也支持环境变量 `MAPS_API_KEY`。Gradle 属性优先。配置后重新构建并安装应用。真实密钥不要写入仓库内的 `gradle.properties`、资源文件或 README。

**无 Maps Key 也能录制、保存和计时。** 默认构建使用本地轨迹示意。若要在道路底图上手动选择或调整计时线端点，请配置 Google Maps。包名、SHA-1 限制、配置优先级及排错步骤见 [Maps / GPS 接入说明](docs/maps-gps-integration.md)。

## 使用流程

**查看车况**　停车后进入「车况」，点击「演示」或「连接 ELM327」。经典蓝牙可按弹窗提示到系统设置配对，BLE 在页内搜索，Wi-Fi 先连接适配器热点。详见[连接与数据说明](docs/ghibli-elm327.md)。

**赛道计时**

1. 在“赛道”页进入录制，授予精确位置权限并开启系统定位。开始录制后行进至少 100 米。
2. 在本地轨迹模式点击「生成计时线」，选择「闭合赛道」或「独立终点」。核对预览中绿色起点线和可选的红色终点线，再点击「保存赛道」。继续录制后需重新生成。已配置底图时，在地图上依次点选道路两侧设置计时线。
3. 从赛道详情进入计时，或在“实时”页选择赛道，点击“启用自动计时”。首次通过起点后开始，以首次通过方向为准。
4. 闭合赛道再次同向通过起点完成一圈。独立终点路线到达终点完成一次，再等待下一次起点。
5. 在“回顾”页按赛道查看成绩与最佳圈。使用手动模式时，点击“手动过线”记录未关联赛道的成绩。

生成计时线时，起点和终点附近需要有至少 10 米连续位移。计时线宽 24 米，方向来自附近的行驶轨迹。录制时把首尾放在直道上，保存前检查计时线是否横跨预期路线。

录制页的「匹配容差」仅用于重录匹配。连续路线按行驶顺序比较，命中已有赛道时会更新该赛道。分段路线始终另存。旧版数据库升级时会保留已有赛道和里程。旧数据没有断点标记，无法还原过去的暂停位置。

旋转屏幕保留当前会话。应用进入后台会暂停计时和录制。自动计时暂停或定位质量不足会放弃未完成圈，继续后需重新通过起点，手动计时则保留暂停前用时。已完成成绩保留，进程结束后不恢复未完成计时或未保存轨迹。

## 开发与验证

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew connectedDebugAndroidTest
```

建议在独立模拟器运行设备测试，部分测试会写入并清空测试应用的圈速历史。合成轨迹覆盖过线几何与方向、抖动和静止漂移、分段里程、本地计时线生成、数据库升级、历史筛选、赛道修改后重新加载和页面恢复。另有配色升级、重新连接不同设备、转速量程、压力单位、峰值重置及连接生命周期测试。

GitHub Actions 执行单元测试、Lint、APK 构建和 Git 全历史密钥扫描。

| 代码入口 | 职责 |
| --- | --- |
| [`SessionViewModel.kt`](app/src/main/java/com/example/racerstats/SessionViewModel.kt) | 会话、GPS 样本处理与圈速历史 |
| [`appearance/`](app/src/main/java/com/example/racerstats/appearance) | 皮肤设置与全局配色 |
| [`obd/`](app/src/main/java/com/example/racerstats/obd) | ELM327 通信、传感器探测与车况仪表 |
| [`timing/`](app/src/main/java/com/example/racerstats/timing) | 单调时钟、过线判定与参考圈 |
| [`location/`](app/src/main/java/com/example/racerstats/location) | 系统 GPS、GNSS 状态与权限 |
| [`maps/`](app/src/main/java/com/example/racerstats/maps) | 地图配置提示与无 Key 时的本地轨迹示意 |
| [`track/`](app/src/main/java/com/example/racerstats/track) | 录制、Room 存储与赛道页面 |

## 当前边界

- 自动计时已通过合成轨迹和模拟器验证。真实精度、丢星表现和功耗仍需真机 / 实车测试。毫秒格式与插值结果不代表手机具备毫秒级定位精度。
- ELM327 通过虚拟蓝牙与本地 TCP 应答器验证，尚未经过实车验证。仅使用标准 OBD-II 当前数据，未接入厂商私有诊断协议。
- 手机 GPS 流程不依赖蓝牙。Dragy 解析保留为协议示例，尚未完成真实设备协议验证与接入。
- 当前没有后台定位服务、圈速趋势图或数据导出，也没有自建云端同步服务。
- 历史公开密钥和构建产物已做仓库清理。曾公开的密钥仍需在服务商控制台撤销或轮换，见[安全清理记录](docs/security-cleanup.md)。

更多开发说明见[自动计时说明](docs/automatic-timing.md)和[优化记录](docs/optimization-notes.md)。

## License

[MIT](LICENSE)
