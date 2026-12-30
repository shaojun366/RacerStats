# 赤弧 1.3.1 验证记录

验证范围为本地安装包和 Android 模拟器。三台模拟器分别运行赤弧、虚拟 Dragy Pro 和虚拟 KONNWEI。它们通过 Android 蓝牙栈通信，车辆和卫星读数全部由测试程序生成。

**结论**　Android 12L 上同时接收 BLE 定位和 OBD 数据的两种组合都跑通了。一次系统蓝牙进程重启导致两路中断，定位自动恢复，车况需手动重连。尚未在 Pixel 3a、实物接收器、实物适配器或车辆上验证此版本。

## 安装包和测试范围

本次验证使用 `RedArc-1.3.1.apk`，包名为 `com.example.racerstats`，版本代码为 5，最低 API 26，目标 API 34。这个 release 包关闭了调试，使用与 1.2 相同的本地 Android 调试证书签名，供个人覆盖测试。APK v2 与 v3 签名校验通过。在 Android 12L 上读取已安装的 `base.apk`，SHA-256 与下方安装包一致。

```text
a6206d404c964d90c4eecb6e168abf5eee9a5a4c2793ef72dc7a22c00e51d6a7  RedArc-1.3.1.apk
```

| 检查 | 结果 | 范围 |
| --- | --- | --- |
| JVM 单元测试 | Debug 和 Release 各通过 104 项 | 同一组用例，沿用构建报告 |
| Android Lint | 两个构建变体各 0 错误、75 警告 | 警告仍存在 |
| Android 14，API 34 | 34/34 通过 | 沿用 release 包和匹配的 release 测试包结果，本轮未重跑 |
| Android 12L，API 32 | 4 项定向检查最终通过 | 首轮通过 2 项，另 2 项在关闭模拟器动画后复测通过 |

Android 14 模拟器从 1.2 经 1.3 覆盖升级至 1.3.1 后，保留了脉冲紫、手动圈速 `00:02.459` 和 `ArcRun12` 赛道的 0.250 km 路线及独立起终点。1.3.1 修复了横屏切回竖屏时 GPS 读数控件恢复失败的问题。升级后在计时中往返旋转三次，进程保持运行。

## Android 12L 定向检查

测试用 AOSP API 32 ARM64 模拟器，分辨率 1080 × 2220，密度 440 dpi。初次运行通过了横屏配对入口可见性和切页、退后台的车况连接生命周期检查。后者使用测试适配器接口。下方双设备验证另走系统蓝牙。

首轮旋转后立即点击 GPS，两个用例没有进入预期弹窗。保留系统动画，等待画面稳定后手动点击可正常打开。仅关闭模拟器动画复测了回退开关保存和横竖屏往返这两项，两项都通过。随后恢复默认动画，完成下方手动测试。自动化在默认动画下仍有时序风险。

<details>
<summary>查看四项用例及测试包配置</summary>

测试运行器为 `androidx.test.runner.AndroidJUnitRunner`。构建测试包时将 `testBuildType` 临时设为 `release`，与目标 APK 使用相同的本地测试证书。没有更改项目的默认签名配置。

| 用例 | 结果 |
| --- | --- |
| [CockpitTest](../app/src/androidTest/java/com/example/racerstats/CockpitTest.kt) · `pairingMethodsAreVisibleWithoutScrolling` | 首轮通过 |
| [InstrumentsIntegrationTest](../app/src/androidTest/java/com/example/racerstats/InstrumentsIntegrationTest.kt) · `realAdapterStaysConnectedAcrossTabsAndStopsWhenBackgrounded` | 首轮通过 |
| CockpitTest · `fallbackIsSelectableSavedAcrossRecreationAndDoesNotSilentlyStartGps` | 首轮未找到 `usePhone`，关闭动画后通过 |
| CockpitTest · `rotatingBackToPortraitRestoresReadoutsAndSelectedPage` | 首轮按返回后退出活动，关闭动画后通过 |

</details>

### 两种蓝牙组合

在 12L 模拟器内通过系统弹窗授予前台精确定位和附近设备权限。赤弧搜索并选中模拟接收器。外设日志依次记录通知订阅成功、读取控制特征、启动请求正确。每份 100 字节的合成定位报文按 20 字节分片发送。应用显示 25.0 Hz、18 颗卫星和 90.0 km/h，覆盖 [DragyBle](../app/src/main/java/com/example/racerstats/location/DragyBle.kt) 中旧版 GATT 读取、写入与通知回调。

| 与 BLE 定位同时工作的车况连接 | 适配器侧观察 | 应用侧观察 |
| --- | --- | --- |
| [低功耗蓝牙 BLE](../app/src/main/java/com/example/racerstats/obd/AndroidBleLink.kt) | 应用通过 FFF2 发送指令，从 FFF1 通知接收分片应答。手动重连后约 115 秒内收到 243 次转速请求、242 次车速请求 | 横屏切页、转竖屏再返回，定位和车况同时可见 |
| 经典蓝牙 SPP | 两台模拟器核对系统确认码后完成配对。串口日志记录 `SPP connected`，约 246 秒内收到转速、车速请求各 578 次 | 车况收到 12/12 项模拟读数，转速 6144 RPM、车速 82 km/h。录制与自动计时期间串口持续轮询 |

请求数来自适配器日志中的 `010C`、`010D`，不代表车辆传感器刷新率。实际 KONNWEI 型号、配对方式和可用 PID 仍需确认。

| 双 BLE 实时页 | BLE 定位与经典蓝牙车况 |
| --- | --- |
| [![GPS 和 OBD 分别为 90 与 82 km/h](screenshots/api32-dual-ble.png)](screenshots/api32-dual-ble.png) | [![完整的模拟仪表读数](screenshots/api32-spp.png)](screenshots/api32-spp.png) |

### 中断与恢复

| 条件 | 结果 |
| --- | --- |
| 只停发定位数据，允许回退 | 手机 GPS 接管，模拟速度为 37.0 km/h。恢复发送后再次显示外置定位 |
| 关闭虚拟定位器，再启动 | [手机 GPS 显示 29.6 km/h](screenshots/api32-fallback.png)，OBD 继续轮询。重连、订阅后外置定位恢复到 25.0 Hz 和 90.0 km/h |
| 关闭手机回退，再停发外置数据 | [速度、频率和精度清空](screenshots/api32-external-only.png)。即使注入手机位置，也保持等待外置定位。恢复数据后重新显示读数 |
| 只断开经典蓝牙适配器 | 实时页提示 OBD 连接中断，外置定位仍为 25.0 Hz |
| 进入系统设置 | 两路虚拟外设均记录断开。返回前台后外置定位自动恢复，车况由用户重新连接 |

**一次系统异常**　首次双 BLE 测试期间，Android 12L 的 `com.android.bluetooth` 发生一次原生崩溃，系统随后重启蓝牙服务。赤弧进程号保持不变，手机定位接管，外置定位自动重连。[车况读数和峰值清空](screenshots/api32-obd-interrupted.png)，手动重连适配器后恢复。后续测试结束时系统累计仍为一次。具体诱因未确定，不能据此判断真实手机的长时间连接稳定性。

### 分段轨迹与自动计时

1. 在没有地图密钥的构建中使用合成路线录制。测试轨迹包含坐标跳变和定位源切换，间隔处没有绘制连线。生成独立起终点后保存，再次打开时[详情显示 0.124 km、5 段及 9 个简化轨迹点](screenshots/api32-split-track.png)。[高德看起点弹出确认框](screenshots/api32-map-confirm.png)后取消，未打开外部地图。
2. 载入该路线并启用自动计时。虚拟外置定位通过起点后进入第 1 圈。计时画面显示 `00:04.235` 后暂停定位流，手机 GPS 接管。应用提示本圈未记录，回到等待起点。恢复外置定位后仍等待起点，结束后[回顾页为 0 圈](screenshots/api32-history.png)。

| 外置定位通过起点 | 切换定位源后重新等待起点 |
| --- | --- |
| [![第一圈计时中](screenshots/api32-timing.png)](screenshots/api32-timing.png) | [![手机接管后提示本圈未记录](screenshots/api32-switch.png)](screenshots/api32-switch.png) |

## 待实测

- Pixel 3a 覆盖安装、系统权限、横屏尺寸、温度和耗电。本轮没有接入实体手机。
- 实物 Dragy Pro 的广播、固件、采样频率与遮挡恢复，实物 KONNWEI 的型号、协议及并发稳定性。可按[双设备指南](dragy-pro.md)在停车时连接。
- 2015 Ghibli、911（992）等实车提供的 PID，实际路线定位偏差及自动计时准确性。模拟器中的连接成功和合成圈速不能证明实车性能。
