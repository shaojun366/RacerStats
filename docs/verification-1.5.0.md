# RED ARC 1.5.0 本地验证

本次验证面向[车辆档案与转速条](vehicle-profiles.md)。本地安装包 `RedArc-1.5.0.apk` 共 6,235,049 字节，包名 `com.example.racerstats`，版本代码 7。最低 Android 8.0，目标 Android 14。Release 构建关闭调试，沿用 1.4.0 的本地 Android 测试证书，供个人覆盖测试。APK v2、v3 签名、ZIP 对齐以及与 1.4.0 的签名证书比对均通过。

```text
63e4e3e6713cc0248d0c989ace999794b5e02c3ed919d0a3927e71a4f412d45d  RedArc-1.5.0.apk
```

## 自动检查

| 检查 | 结果 |
| --- | --- |
| Debug 和 Release 单元测试 | 同一组 111 项各通过 111 项，无跳过 |
| Android Lint | 两个变体各 0 错误、74 条警告，与 1.4.0 数量相同 |
| Android 14 模拟器，1080 × 2220 | Release 设备测试 49/49 通过 |
| Android 14 最终签名包复测 | 720 × 1280 窄屏 6/6 通过，恢复常规尺寸后车辆档案 9/9 通过 |
| Android 12L 模拟器，1080 × 2220 | 最终签名包设备测试 49/49 通过 |
| Pixel 3a 的 Mac 本地安装脚本 | 语法检查通过，模拟 ADB 的 8 个场景符合预期 |

设备测试通过临时 Gradle 配置把 `testBuildType` 指向 `release`，测试应用与被测应用使用同一张证书。Android 14 完整回归后重新签名，逐项比对 1053 个非签名文件，内容相同。两个模拟器安装的最终 `base.apk` 的 SHA-256 均与上方校验值一致。

- [车辆档案设备测试](../app/src/androidTest/java/com/example/racerstats/VehicleIntegrationTest.kt)涵盖首次授权、预览、当前连接的手动选择、不同 VIN 间的切换、重启恢复、编辑时识别完成、清除绑定以及读数缺失。另有[横屏与窄屏测试](../app/src/androidTest/java/com/example/racerstats/CockpitTest.kt)检查关键控件是否完整可见。
- [识别测试](../app/src/test/java/com/example/racerstats/obd/VehicleIdTest.kt)检查不同帧格式、不完整或混合响应和本机识别码。[轮询测试](../app/src/test/java/com/example/racerstats/obd/MonitorTest.kt)检查默认不查询 VIN、连接中开启、超时重连和断线。[转速测试](../app/src/test/java/com/example/racerstats/obd/VehicleProfileTest.kt)检查原厂参考点、标记范围和缺失数据。
- 本地安装脚本的模拟场景覆盖设备离线、型号不符、非机主用户、应用在前台、安装报错、安装后校验不符、安装成功和安装前校验不符。没有向实体手机安装。

## Android 12L 覆盖升级

在只读模拟器副本上从 1.3.1 升级至 1.4.0，切换到指挥中枢并手动记录一圈。结束计时后用 `adb install -r` 覆盖升级至 1.5.0。首次安装时间保持不变。启动后仍为 COMMAND，定位偏好为 Dragy Pro。回顾保留手动圈速 00:08.224，赛道列表保留 0.124 km 的合成赛道，详情页可见原有分段和起终点。

## Wi-Fi 模拟适配器

通过本机回环地址使用合成 ELM327 响应验证 Wi-Fi 连接。车辆 A 绑定 Ghibli 330，车辆 B 首次出现时重新确认并绑定 992.2 Carrera S。重启进程后，车辆 A 改用带帧头的响应，仍匹配原档案。车辆 B 恢复自己的选择。残缺 VIN 回退到手动选车。转速无数据时只显示其余 11 项，当前转速高亮消失，峰值保留到断开。

故意延迟 VIN 响应使其超时。应用关闭旧连接后只重连一次。第二条连接未再查询 VIN，模拟端收到 34 次转速请求。

## 蓝牙换车和双设备

Android 12L 运行最终签名包，使用 Android 13 之前的蓝牙回调。另两台 Android 14 模拟器分别模拟 KONNWEI 和 Dragy Pro，使用各自的系统蓝牙栈。KONNWEI 模拟端按每条通知最多 10 字节拆分 VIN 响应，两辆合成车辆只有 VIN 最后一位不同。表中的请求次数来自模拟端日志。

| 操作 | 观察结果 |
| --- | --- |
| 同一 BLE 适配器依次连接 A、B、无 VIN、无 VIN、A、B | 6 次连接各查询 VIN 一次。A、B 首次均要求确认，分别绑定 Ghibli 330 和 992.1 Carrera S。末两次自动恢复各自档案。另测重启应用后重新连接 A，匹配成功 |
| 无 VIN 时临时选 992.2 Carrera S | 断开后再连回到「手动选车」，保留 12/12 项传感器读数 |
| Dragy 持续发送定位时从 B 换回 A | [BLE 仪表](screenshots/vehicle-ghibli-ble.png)显示 Ghibli 330，OBD 为 6144 rpm、82 km/h。实时页的外置定位为 25 Hz、90.0 km/h |
| 外置接收器停发约 5 秒 | 定位回退到模拟手机 GPS，显示 1 Hz、0.0 km/h。停发窗口内观测到 10 次转速和 10 次车速请求。恢复后自动切回 25 Hz，车型保持不变 |
| 同车改用经典蓝牙 SPP | 串口已连接，应用自动恢复之前用 BLE 绑定的 Ghibli 330 |
| 关闭匹配后以 SPP 连接 B，再打开匹配 | 开启前各查询 26 次转速与车速，VIN 查询为零。开启后只查询一次 VIN，[恢复 992.1 Carrera S](screenshots/vehicle-carrera-spp.png)，保持外置定位 |
| 停止模拟 OBD 适配器 | 提示连接中断，清空本次读数、峰值、车型和转速参考。外置定位仍为 25 Hz |

## 仍需实测

圈速、定位、车速、转速和车辆标识均为合成数据。未实测 Pixel 3a、实体 Dragy Pro、KONNWEI 或其他 ELM327 适配器。具体车辆能否返回 VIN 和各项 PID、实际刷新率、长时间双设备稳定性和仪表红区均待实车确认。原厂参数与实车仪表可能存在差异，请以原车仪表为准。
