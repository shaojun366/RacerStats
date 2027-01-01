<img src="docs/brand/red-arc.png" alt="赤弧，赛道弧线与转速指针" width="88" align="left">

# 赤弧 RED ARC

**[下载 RED ARC 1.6.0 APK（6.3 MB）](https://github.com/shaojun366/red-arc/raw/refs/heads/android-beta/downloads/RedArc-1.6.0.apk)** · [安装说明与校验值](https://github.com/shaojun366/red-arc/tree/android-beta/downloads) · [验证记录](docs/verification-1.6.0.md)

支持 Android 8.0 及以上。个人测试包沿用旧版测试证书，可直接覆盖同签名旧版。遇到签名冲突时请保留原应用和本地记录。

用手机 GPS 或 Dragy Pro 录制赛道、自动记圈和回顾成绩。通过 ELM327 和标准 OBD-II 接口同时查看车辆数据。录制、画轨迹和计时都无需地图密钥。

Kotlin · XML / ViewBinding · ViewModel · Room · Hilt · Google Maps

[Dragy Pro 与手机回退](docs/dragy-pro.md) · [ELM327 车况](docs/ghibli-elm327.md) · [Maps / GPS 接入](docs/maps-gps-integration.md) · [完整界面预览](docs/preview.md) · [自动计时规则](docs/automatic-timing.md) · [构建检查](https://github.com/shaojun366/red-arc/actions/workflows/android.yml)

## 1.6.0 发动机工时与电瓶电压

<img src="docs/screenshots/run-hours-landscape.png" alt="模拟车辆的发动机运行时间、零转速电压和近期记录" width="810">

在 **车况** 页点右下方的 **电压 · 工时**，查看本次发动机运行时长。开启 **车辆档案 → 自动匹配** 并保存到本车后，应用会按车累计工时。点电压旁的 **ⓘ** 可离线查看磷酸铁锂启动电瓶说明。查看[工时与电压记录方式](docs/engine-hours.md)和[本地验证范围](docs/verification-1.6.0.md)。

## 车辆档案

<img src="docs/screenshots/vehicle-demo-landscape.png" alt="992.1 Carrera S 横屏演示，转速条上方显示扭矩区间、最大功率点和原厂最高转速" width="810">

在 **车况 → 车辆档案** 或点转速条，选择 2015 Ghibli 330 PS、911 Carrera S（992.1 / 992.2）或通用仪表。未接车时点「预览仪表」即可试用。开启「自动匹配」后，首次接车时确认车型并保存，之后按本机已绑定的 VIN 切换。没有有效 VIN 时回退到通用仪表，可以手动选择，仅本次有效。

转速条上方标出扭矩参考区间与最大功率转速。Ghibli 330 按表盘参考从 6500 rpm 起标红，表底 8000 rpm，实际 ECU 限转未确认。手动输入的红区优先，清空可恢复默认。详见[参数来源与匹配说明](docs/vehicle-profiles.md)。

## 1.4.0 指挥中枢

<img src="docs/screenshots/command-landscape.png" alt="指挥中枢的横屏车况演示，黄色车速与白色转速并排，右侧显示节气门、负荷、增压和温度等数据" width="810">

进入 **设置 → 界面皮肤 → 指挥中枢**，再点 **车况 → 演示** 即可离线体验。黑色网格上用黄色标出车速、计时和主操作，灰色区分未点亮的数码管，红色标出高转速区和连接中断。上图为演示数据。

## 横屏与双设备

<img src="docs/screenshots/command-live.png" alt="指挥中枢横屏计时，左侧显示圈速和 GPS 速度，右侧显示定位状态、发动机转速、OBD 车速及操作按钮" width="810">

- 横屏用左侧导航切页，实时计时、车况和录制页把主读数与操作放在一屏内。
- 在 **设置 → 定位设备** 选择手机，或搜索 Dragy Pro。连接 Dragy 后默认允许手机 GPS 回退。可关闭回退，只接收外置定位。
- 在 **车况 → 连接 ELM327** 选择适配器。连接后切回实时页，OBD 转速与车速仍会更新。上图用两台独立模拟外设提供合成数据，GPS 为 90 km/h，OBD 为 82 km/h。
- 赛道详情可点 **高德看起点**。确认后交给高德地图或浏览器查看起点附近的道路。轨迹和圈速留在本机。

## 通用仪表与配色

| 车况演示 | 连接引导 | 配色预览 |
| --- | --- | --- |
| <img src="docs/screenshots/obd-portrait.png" alt="分段转速条、实时车速和峰值" width="260"> | <img src="docs/screenshots/obd-connect.png" alt="经典蓝牙配对提示、BLE 和 Wi-Fi 入口" width="260"> | <img src="docs/screenshots/skins.png" alt="四套仪表配色的预览" width="260"> |

<img src="docs/screenshots/obd-landscape.png" alt="横屏车况演示，左侧转速和车速，右侧为发动机数据" width="810">

- 在 **车况** 页点「演示」即可离线试用。转速条下方的短线指示本次最高转速。车速、转速和压力各有峰值，点「重置峰值」从当前读数重新统计。
- 在 **设置** 中预览熔岩红、脉冲紫、冰川蓝和指挥中枢。配色应用到实时、赛道、回顾和车况四页，重启后保留。
- 查看基础读数无需选车。2015 款 Ghibli、911（992）和其他兼容车辆共用一套界面。每次连接都重新查询车载电脑支持的项目。上图为模拟读数，实际可用项目取决于车辆与适配器。

新装默认熔岩红。原来选用黑金的用户升级后自动切换到指挥中枢，其他三种配色保持原有选择。桌面名称为 **RED ARC**，Android 应用 ID 保留为 `com.example.racerstats`。使用相同签名可覆盖升级，保留赛道和圈速。

## 赛道计时预览

<img src="docs/screenshots/track-local-gates-landscape.png" alt="赤弧横屏录制预览，轨迹、比例尺、计时线和保存操作位于同一屏" width="810">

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
git clone https://github.com/shaojun366/red-arc.git
cd red-arc
./gradlew assembleDebug
```

Windows 使用 `gradlew.bat`。通过 `JAVA_HOME` 或 Android Studio 的 Gradle JDK 设置选择 JDK 17，通过 `ANDROID_HOME` 或本地 `local.properties` 的 `sdk.dir` 指定 SDK。

APK 默认输出到 `app/build/outputs/apk/debug/app-debug.apk`。也可在成功的 [GitHub Actions](https://github.com/shaojun366/red-arc/actions/workflows/android.yml) 运行中下载构建产物。CI 默认不注入地图密钥。

### 可选的 Google Maps 底图

在 Google Cloud 中启用 **Maps SDK for Android** 并配置受限密钥，随后在个人的 `~/.gradle/gradle.properties` 添加以下配置。

```properties
MAPS_API_KEY=your_key_here
```

也支持环境变量 `MAPS_API_KEY`。Gradle 属性优先。配置后重新构建并安装应用。真实密钥不要写入仓库内的 `gradle.properties`、资源文件或 README。

**无 Maps Key 也能录制、保存和计时。** 默认构建使用本地轨迹示意。若要在道路底图上手动选择或调整计时线端点，请配置 Google Maps。包名、SHA-1 限制、配置优先级及排错步骤见 [Maps / GPS 接入说明](docs/maps-gps-integration.md)。

## 使用流程

**查看车况**　停车后进入「车况」，点击「演示」或「连接 ELM327」。经典蓝牙可按弹窗提示到系统设置配对，BLE 在页内搜索，Wi-Fi 先连接适配器热点。详见[连接与数据说明](docs/ghibli-elm327.md)。

**选择定位源**　首次使用请允许精确位置并开启系统定位。只用手机 GPS 无需蓝牙。连接外置设备时按系统提示允许附近设备。详见[定位源、回退与双连接](docs/dragy-pro.md)。

**赛道计时**

1. 在“赛道”页进入录制，授予精确位置权限并开启系统定位。开始录制后行进至少 100 米。
2. 在本地轨迹模式点击「生成计时线」，选择「闭合赛道」或「独立终点」。指挥中枢用黄色标记起点，其他皮肤用绿色。独立终点用红色标记。核对后点击「保存赛道」。继续录制后需重新生成。已配置底图时，在地图上依次点选道路两侧设置计时线。
3. 从赛道详情进入计时，或在“实时”页选择赛道，点击“启用自动计时”。首次通过起点后开始，以首次通过方向为准。
4. 闭合赛道再次同向通过起点完成一圈。独立终点路线到达终点完成一次，再等待下一次起点。
5. 在“回顾”页按赛道查看成绩与最佳圈。使用手动模式时，点击“手动过线”记录未关联赛道的成绩。

生成计时线时，起点和终点附近需要有至少 10 米连续位移。计时线宽 24 米，方向来自附近的行驶轨迹。录制时把首尾放在直道上，保存前检查计时线是否横跨预期路线。

录制页的「匹配容差」仅用于重录匹配。连续路线按行驶顺序比较，命中已有赛道时会更新该赛道。分段路线始终另存。旧版数据库升级时会保留已有赛道和里程。旧数据没有断点标记，无法还原过去的暂停位置。

旋转屏幕保留当前会话。应用进入后台会暂停计时和录制。自动计时暂停或定位质量不足会放弃未完成圈，继续后需重新通过起点，手动计时则保留暂停前用时。已完成成绩保留，进程结束后不恢复未完成计时或未保存轨迹。

## 开发与验证

[1.4.0 验证记录](docs/verification-1.4.0.md)包含换肤、窄屏布局和覆盖升级结果。[1.3.1 验证记录](docs/verification-1.3.1.md)保留了旧版蓝牙回调、双设备断连与恢复的测试过程。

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
| [`location/`](app/src/main/java/com/example/racerstats/location) | 系统 GPS、Dragy Pro BLE、定位源切换与 GNSS 状态 |
| [`maps/`](app/src/main/java/com/example/racerstats/maps) | 本地轨迹、高德起点链接与可选底图 |
| [`track/`](app/src/main/java/com/example/racerstats/track) | 录制、Room 存储与赛道页面 |

## 当前边界

- 自动计时已通过合成轨迹和模拟器验证。真实精度、丢星表现和功耗仍需真机 / 实车测试。毫秒格式与插值结果不代表手机具备毫秒级定位精度。
- ELM327 通过虚拟蓝牙与本地 TCP 应答器验证，尚未经过实车验证。仅使用标准 OBD-II 当前数据，未接入厂商私有诊断协议。
- Dragy Pro 和两种 OBD 蓝牙组合已通过独立模拟外设验证，仍需实物确认型号、固件和长时间连接表现。定位源切换时会中止未完成的自动圈，录制另起一段。
- 当前没有后台定位服务、圈速趋势图或数据导出，也没有自建云端同步服务。
- 历史公开密钥和构建产物已做仓库清理。曾公开的密钥仍需在服务商控制台撤销或轮换，见[安全清理记录](docs/security-cleanup.md)。

更多开发说明见[自动计时说明](docs/automatic-timing.md)和[优化记录](docs/optimization-notes.md)。

## License

[MIT](LICENSE)
