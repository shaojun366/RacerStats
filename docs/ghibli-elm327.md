# ELM327 车况 · Ghibli 与 911（992）

在赤弧右上角打开 **设置 → 车况车型**，或点击「车况」左上角的车型名。应用记住上次选择，不读取 VIN 来猜车型。连接适配器期间请先断开再切换。演示中切换车型会立刻重置模拟读数。

| 车型配置 | 仪表量程 | 压力卡 |
| --- | --- | --- |
| 玛莎拉蒂 Ghibli · 2015（默认） | 0–8,000 rpm | 增压估算，bar |
| 保时捷 911（992）· 涡轮增压 | 0–9,000 rpm | 增压估算，bar |
| 保时捷 911（992）· 自然吸气 | 0–9,000 rpm | 进气歧管绝对压力，kPa |

例如 992 Carrera 可选涡轮增压，992 GT3 可选自然吸气。两套 911 仪表采用相同的显示范围，参考了 GT3 的 9,000 rpm 上限。请以本车原厂仪表为准，颜色和量程仅用于显示。[保时捷 992 发动机介绍](https://newsroom.porsche.com/en/press-kits/60-Years-Porsche-911/8.-Generation---Motoren.html) · [保时捷 GT3 技术说明](https://newsroom.porsche.com/en/2021/products/porsche-911-gt3-technical-fine-tuning-performance-enhancement-24111.html)

点击「演示」可以离线查看仪表。点击「连接 ELM327」后，只有收到车辆的有效读数才会进入「实时监测」。以下截图全部使用演示数据。

| 911 涡轮增压 | 911 自然吸气 |
| --- | --- |
| <img src="screenshots/porsche-992.png" alt="911 的涡轮增压配置与节气门" width="300"> | <img src="screenshots/porsche-992-na.png" alt="911 自吸版的歧管绝压与九千转刻度" width="300"> |

<img src="screenshots/ghibli-landscape.png" alt="Ghibli 横屏演示，左侧车速和转速，右侧为增压、节气门、温度和电压" width="760">

## 连接适配器

请停车后操作。将适配器插入车辆诊断接口，按车辆和适配器说明打开点火电源。关闭其他占用适配器的诊断应用。

| 适配器 | 如何连接 |
| --- | --- |
| 经典蓝牙 SPP | 先在 Android 蓝牙设置中配对。选择「经典蓝牙」，核对名称和地址末尾，再选中设备。 |
| 低功耗蓝牙 BLE | 选择「低功耗蓝牙」，从 10 秒扫描结果中点选适配器。需要设备提供兼容的串口服务和 ELM327 指令集。 |
| Wi-Fi | 先在系统设置中连接适配器热点。选择「Wi-Fi」，按说明书填写局域网 IPv4 地址和端口。预填值为 `192.168.0.10` 和 `35000`。 |

Android 12 及以上在使用蓝牙时申请附近设备权限。Android 8–11 使用 BLE 扫描时还需要定位权限并启用定位服务。演示、Wi-Fi 连接和原有 GPS 计时都无需蓝牙权限。设备由用户点选，应用不会自动连接扫描到的设备。

横放手机可切到双栏仪表。旋转屏幕或换肤时保留连接。选择「断开连接」、切换底部标签或将应用送入后台会停止采集并清空数值。重新打开后需手动连接。车况数据仅用于前台显示，不存入圈速或上传到服务器。

## 读数与来源

车型标签是显示配置。应用通过 ELM327 探测本车提供的标准 OBD-II 当前数据，每辆车的可用项目可能不同。点击右上角信息图标，可查看打开时的压力读数和缺失的项目。

| 项目 | Mode 01 PID | 显示单位与说明 |
| --- | --- | --- |
| 车速 | `0D` | km/h，独立于计时页的 GPS 车速 |
| 转速 | `0C` | rpm，上方分段条按千转/分刻度显示。颜色不代表厂家转速限制 |
| 增压估算 | `0B`、`33` | （歧管绝对压力 − 大气压）÷ 100，单位 bar。负值表示歧管压力低于大气压 |
| 歧管绝压 | `0B` | 911 自然吸气配置直接显示 kPa，无需大气压读数 |
| 节气门开度 | `11` | %，表示节气门位置，不能当作油门踏板位置 |
| 冷却液温度 | `05` | °C |
| 机油温度 | `5C` | °C |
| 进气温度 | `0F` | °C |
| ECU 电压 | `42` | V。车辆未报告该项时，尝试用 `ATRV` 读取适配器输入电压，并标为「适配器电压」 |

**横线表示没有有效数据。** 车辆返回零速时显示 0。缺少歧管压力或大气压时不估算增压，未提供机油温度时不使用水温代替。底部计数统计车辆已报告的原始 PID。增压使用两项原始读数，适配器自身的电压不计入。

## 连接异常

- **找不到设备**　核对适配器的连接类型。经典蓝牙设备需要先配对。BLE 设备须支持 FFF0（FFF1 通知、FFF2 写入）、FFE0（FFE1 双向）或 Nordic UART 串口布局。
- **连接后一直等待读数**　首次搜索车辆协议可能需要几十秒。若提示车辆未响应，请检查点火状态和接口，再尝试重连。
- **只有部分读数**　点击信息图标核对车辆报告的项目。不同发动机和 ECU 版本可能开放不同的数据。此版本不查询玛莎拉蒂或保时捷的私有诊断地址。
- **超时或中断**　检查供电、蓝牙距离或热点连接。确认适配器未被其他应用占用后重新连接。

## 实现与验证

[协议与连接代码](../app/src/main/java/com/example/racerstats/obd/)使用单条指令串行收发，等到 `>` 提示符才发送下一条。初始化 ELM327 后从 `0100` 开始查询支持位图，仅按续页标记读取 `0120` 和 `0140`。应答支持无帧头格式，以及 11 位和 29 位 OBD CAN 单帧。仅在帧头、单帧长度和请求项目匹配时接受 8 字节填充帧。车辆查询仅使用 Mode 01，不执行清码、编码或车辆控制。转速、车速、歧管压力和节气门优先刷新，温度等项目轮询更新。数据无效或过期时清除相应显示。

[单元测试](../app/src/test/java/com/example/racerstats/obd/)覆盖指令分帧、位图、单位换算、缺失数据与中断。[设备测试](../app/src/androidTest/java/com/example/racerstats/ObdIntegrationTest.kt)覆盖演示、旋转、切页、后台停止、部分读数与连接中断。开发时使用两台 Android 14 模拟器测试经典蓝牙和 BLE FFF0，使用本地 TCP 应答器测试 Wi-Fi。[车型测试](../app/src/androidTest/java/com/example/racerstats/VehicleProfileTest.kt)另用带填充的 CAN 模拟应答核对 9,000 rpm、95 kPa、缺失大气压、配置保存和连接中禁止换车。尚未使用实体适配器与 Ghibli 或 911（992）实车验证。

参考资料包括 [ELM327 指令手册](https://www.elmelectronics.com/wp-content/uploads/2020/05/ELM327DSL.pdf)、[OBD-II 参数表](https://www.csselectronics.com/pages/obd2-pid-table-on-board-diagnostics-j1979)、[OBDLink CX 串口说明](https://support.obdlink.com/support/solutions/articles/43000746707-obdlink-cx-adapter-notes)和 [Android 蓝牙权限说明](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions)。
