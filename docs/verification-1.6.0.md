# RED ARC 1.6.0 本地验证

本版加入[按车记录发动机工时和电瓶电压](engine-hours.md)，并更新 [Ghibli 330 转速条](vehicle-profiles.md)。验证使用 Android 模拟器、合成车辆数据和本机回环连接。截图均为模拟器运行时直接截取。

## 安装包

- 本地 Release 包 `RedArc-1.6.0.apk`，6,284,369 字节，版本代码 8。包名 `com.example.racerstats`，最低 Android 8.0，目标 Android 14，关闭调试。
- 沿用 1.5.0 的本地 Android 测试证书，供个人覆盖试用。验证 APK v2 / v3 签名、ZIP 对齐、签名证书一致性。与 Gradle 输出逐项比较，1,056 个非签名条目内容一致。
- 测试通过临时 Gradle 配置将 `testBuildType` 设为 `release`。项目未写入本机签名配置。Android 12L、Android 14 和窄屏复测均从设备回读 `base.apk` 的 SHA-256，与下列值一致。

```text
717dd716206a79975606f2d5eae48bca5060f9d9ebd9c3a0f3508a03f8dc7236  RedArc-1.6.0.apk
```

## 自动检查

| 检查 | 结果 |
| --- | --- |
| Debug 和 Release 单元测试 | 同一组 119 项分别通过，无跳过 |
| Android Lint | 两个变体各 0 错误、74 条警告，与 1.5.0 数量相同 |
| Android 12L，API 32，1080 × 2220，440 dpi | 最终签名包 57/57 通过 |
| Android 14，API 34，1080 × 2220，440 dpi | 最终签名包 57/57 通过 |
| Android 12L，720 × 1280，360 dpi | 单独复测 7/7 通过，涵盖仪表、电压按钮、工时和电瓶说明、车辆档案、指挥中枢标题、配对入口及赛道录制横屏布局 |
| Pixel 3a 的 Mac 安装脚本 | 语法检查通过。模拟 ADB 验证离线、错误机型、非机主、前台运行、安装失败、设备校验失败、成功和本地包被改动共 8 个场景 |

首次设备测试暴露两处测试问题。圈速测试直接启动计时后，需等待按钮启用和列表完成布局，现同时断言本次新圈已写入历史。旧版已开启自动匹配时，模拟适配器需处理额外的 VIN 查询，未提供 VIN 时返回 `NO DATA`。调整测试后，两台模拟器都重新跑完了完整套件。

- [工时单元测试](../app/src/test/java/com/example/racerstats/obd/EngineHoursTest.kt)覆盖 ECU 累计秒数的支持位、分帧、超时、转速采样间断、历史轮换、电压来源和时间。
- [工时设备测试](../app/src/androidTest/java/com/example/racerstats/RunIntegrationTest.kt)覆盖两辆车共用适配器、确认前工时归属、零转速保存、断线与重启、关闭匹配和清除绑定、两个离线说明入口。
- [车辆档案测试](../app/src/androidTest/java/com/example/racerstats/VehicleIntegrationTest.kt)和[横屏测试](../app/src/androidTest/java/com/example/racerstats/CockpitTest.kt)验证转速参考、手填值、缺数、旋转和可见性。

## 从 1.5.0 升级与模拟车辆

Android 14 上先在 1.5.0 开启自动匹配，分别绑定两个模拟 VIN，再以覆盖方式安装 1.6.0。系统记录的首次安装时间保持不变。通过本机模拟 ELM327 的 Wi-Fi 接口验证以下流程。

| 操作 | 实际观察 |
| --- | --- |
| 连接 Ghibli 330，旧档案红区留空 | 自动恢复车型。[表盘标记 6500 rpm，表底 8000 rpm](screenshots/ghibli-dial-landscape.png)。模拟转速达到标记时仪表变红。未提供有效 ECU 工时，其他读数可用 |
| 改连 992.1 Carrera S | 恢复手填 7200 rpm。零转速时本次和本机工时均为零，ECU 快照单独显示 1641 h 49 m |
| 运行后回到零转速，再断开重连 | 首次零转速电压记录 13.02 V。下次为 13.20 V，显示同来源增加 0.18 V。运行时实时值 13.75 V 与零转速记录分开，[两次明细和本机累计同屏可见](screenshots/run-hours-landscape.png) |
| 打开电压旁的 ⓘ | [电瓶说明](screenshots/battery-guide-landscape.png)显示静置复查参考、厂商运行电压示例和电量关系，不根据实时 OBD 值推算电量 |
| 中止模拟适配器连接，再强制停止并重开应用 | 电压由实时变为带时间的末次读数，两次连接记录、累计工时、零转速电压和差值都保留 |

本机累计按毫秒相加后显示到秒。逐条显示时各自舍去不足一秒的部分，明细显示值之和可能与累计显示值相差几秒。

## 仍需实测

本版尚未在实体 Pixel 3a、实体 KONNWEI / ELM327、Dragy Pro 或两辆实车上验证。两车是否支持 `01 7F`、熄火后 ECU 的响应时间、实际电瓶端电压与 OBD 的差异、适配器休眠电流以及 Ghibli 实际 ECU 限转均待实测。应用无法切断 OBD 接口供电，也无法在断开后继续采集。
