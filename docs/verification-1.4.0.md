# RED ARC 1.4.0 验证记录

本次验证使用 [RedArc-1.4.0.apk](https://github.com/shaojun366/red-arc/raw/refs/heads/android-beta/downloads/RedArc-1.4.0.apk)。Android 应用 ID 仍是 `com.example.racerstats`，版本代码 6，最低 Android 8.0，目标 Android 14。安装包共 6,194,032 字节，关闭了调试，未配置地图密钥。使用 1.2、1.3.1 同一张本地 Android 调试证书签名，供个人覆盖测试。APK v2、v3 签名和 ZIP 对齐校验通过。

```text
6c1b08acdab9c342e66acdfd068a2193f1b9f4882357380626baed518a558486  RedArc-1.4.0.apk
```

## 自动检查

| 检查 | 结果 |
| --- | --- |
| Debug 和 Release 单元测试 | 同一组 104 项，各通过 104 项，无跳过 |
| Android Lint | 两个变体各 0 错误，74 条警告 |
| Android 14 模拟器，1080 × 2220，440 dpi | 匹配 release 的 Android 设备测试 39/39 通过 |
| Android 14 模拟器，720 × 1280，360 dpi | 从上述用例中选取 4 项窄屏复测，均通过 |

测试包由临时构建设置将 `testBuildType` 设为 `release`，使用与应用相同的证书。仓库里的发布签名配置未变。设备测试期间关闭了测试系统动画。分别从 Android 14 和 Android 12L 模拟器读取已安装的 `base.apk` 哈希，均与上方 SHA-256 一致。

- [外观测试](../app/src/androidTest/java/com/example/racerstats/AppearanceTest.kt)覆盖桌面名称及图标、旧皮肤键值、设置列表、四页配色、七段显示、最佳圈高亮、路线及起终点绘制。切换主题时检查正在运行的计时器和模拟车况连接。
- [横屏测试](../app/src/androidTest/java/com/example/racerstats/CockpitTest.kt)在窄屏复查计圈数与连接状态文字宽度、主要仪表与按钮同屏可见、三种配对入口及赛道录制页。横屏空间紧张时，标题缩为分区编号。短竖屏仍可滚动车况明细。

## 覆盖升级

在 Android 12L 只读模拟器副本上，旧版 1.3.1 已保存一条 0.124 km 的合成赛道。选择旧黑金后手动记录一圈，再以 `adb install -r` 覆盖升级到 1.4.0。启动后主题为 COMMAND，保留 Dragy Pro 偏好、[手动圈速 00:10.902](screenshots/command-history.png)和[赛道详情](screenshots/command-map.png)。计时线仍在原位，路线的五段之间保留断点。

## 横屏双连接与回退

Android 12L 上的应用通过 BLE 分别连接两台 Android 14 模拟器。虚拟 Dragy Pro 以 25 Hz 发送合成定位，虚拟 KONNWEI 回应标准 OBD-II 查询。两台外设均使用 Android 蓝牙栈。下图来自手动计时，自动过线与定位源切换的规则见[自动计时说明](automatic-timing.md)。

| 页面或操作 | 观察结果 |
| --- | --- |
| [车况](screenshots/command-connected.png) | Dragy Pro 已定位，OBD 收到 12/12 项原始读数，显示 6144 RPM、82 km/h 和估算增压 0.62 bar |
| [实时计时](screenshots/command-live.png) | 手动过线后进入第二圈，左侧 GPS 速度为 90.0 km/h，右侧 OBD 为 82 km/h，两个来源分开显示 |
| [暂停外置定位报文](screenshots/command-fallback.png) | 手机 GPS 接管，显示 1 Hz、0.0 km/h。停发期间的 4.5 秒观察窗口内，虚拟适配器仍收到 8 次转速和 8 次车速查询 |
| [恢复外置定位报文](screenshots/command-recovered.png) | 重新显示 Dragy Pro、25 Hz、18 颗模拟卫星和 90.0 km/h。保持原有 OBD 连接 |

## 实测边界

图中的车速、定位和圈速均为合成测试数据。此次没有实体手机、实物 Dragy Pro、KONNWEI 或 ELM327 接入。Pixel 3a 的实际性能、固件兼容性、双设备长时间稳定性、Ghibli 和 911（992）可提供的 PID、实车定位与计时精度仍需现场确认。上一版的虚拟设备断连、回退和重连记录见 [1.3.1 验证](verification-1.3.1.md)。
