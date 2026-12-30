# ELM327 通用车况仪表

进入 **车况 → 连接 ELM327** 选择适配器。赤弧每次连接时都向车辆查询可读取的标准 OBD-II 数据。2015 款玛莎拉蒂 Ghibli、保时捷 911（992）和其他兼容车辆共用一套仪表，无需选择品牌、年份或发动机。应用不读取 VIN。不同车辆、ECU 和适配器开放的项目会有差异。

| 演示仪表 | 配对提示 |
| --- | --- |
| <img src="screenshots/obd-portrait.png" alt="演示模式下的分段转速条、车速和发动机参数" width="300"> | <img src="screenshots/obd-connect.png" alt="ELM327 常见蓝牙名称和配对码" width="300"> |

<img src="screenshots/obd-landscape.png" alt="横屏演示，左侧主仪表与连接按钮，右侧为发动机参数" width="760">

截图中的读数来自演示模式或合成蓝牙数据。停车后点「演示」即可离线体验。连接适配器后，只有收到车辆的有效读数才会进入「实时监测」。

## 连接适配器

<img src="screenshots/obd-connect-landscape.png" alt="横屏连接页同时显示经典蓝牙名称、配对码、BLE 和 Wi-Fi 入口" width="760">

请停车后操作。将适配器插入车辆诊断接口，按车辆和适配器说明打开点火电源。关闭其他占用适配器的诊断应用。

**KONNWEI**　[KW901、KW902、KW903 经典蓝牙版说明书](https://konnwei.com/upload/KW901%20KW902%20KW903%20BT%20user%20manual.pdf#page=1)列出蓝牙名 `KONNWEI OBDII` 和配对码 `1234`。其他型号请先看适配器标签，BLE 版本在赤弧中搜索。只有兼容 ELM327 指令和所选传输方式的适配器才能读取数据。

**经典蓝牙首次配对**　点连接弹窗左下角的「蓝牙设置」，按适配器标签确认设备。常见名称包括 `OBDII`、`OBD2` 和 `ELM327`。如果系统要求 PIN，可按说明书输入，常见配对码为 `1234` 或 `0000`。这些名称和配对码因设备而异。若系统显示随机确认码，请按系统提示核对。[Android 配对说明](https://www.carscanner.info/android-bluetooth/) · [适配器配对示例](https://www.totalcardiagnostics.com/support/Knowledgebase/Article/View/19/15/how-to-install-elm327-usbbluetooth-on-mac-and-obd-software)

| 适配器 | 如何连接 |
| --- | --- |
| 经典蓝牙 SPP | 配对后返回赤弧，选择「经典蓝牙」，核对名称和地址末尾，再选中设备。 |
| 低功耗蓝牙 BLE | 选择「低功耗蓝牙」，从 10 秒扫描结果中点选适配器。需要设备提供兼容的串口服务和 ELM327 指令集。 |
| Wi-Fi | 先在系统设置中连接适配器热点。选择「Wi-Fi」，按说明书填写局域网 IPv4 地址和端口。预填值为 `192.168.0.10` 和 `35000`。 |

Android 12 及以上在使用蓝牙时申请附近设备权限。Android 8–11 使用 BLE 扫描时还需要定位权限并启用定位服务。演示、Wi-Fi 连接和原有 GPS 计时都无需蓝牙权限。设备由用户点选，应用不会自动连接扫描到的设备。

## 看懂仪表

转速条按千转/分标示。初始量程为 9,000 rpm，若读数更高，量程向上扩展到下一个整千转，在本次记录期间保持稳定。颜色仅用于区分刻度，请以原厂仪表的转速限制为准。

**峰值按本次连接记录。** 车速和转速下方分别显示最高值，转速条下方短线指示最高转速。压力峰值分开记录增压和绝压，与左侧读数始终使用相同的单位。点「重置峰值」从当前有效读数重新统计。换肤、旋转和在应用内切换标签会保留实际适配器的连接与峰值。主动断开或退到后台会清空。演示模式在离开车况页时结束。实时页显示独立的 OBD 转速与车速，参见[双设备连接](dragy-pro.md)。车况数据仅在前台显示，不写入圈速记录或上传服务器。

**横线表示没有有效读数。** 车辆返回零速时显示 0。点击信息图标可区分未支持、暂时无数据的项目，并核对歧管压力和大气压。底部计数统计轮询的原始 PID。增压使用两项原始读数，适配器电压不计入。

| 项目 | Mode 01 PID | 显示方式 |
| --- | --- | --- |
| 车速 | `0D` | km/h，独立于计时页的 GPS 车速 |
| 转速 | `0C` | rpm，数字与转速条同步 |
| 压力 | `0B`、`33` | 两项有效时，增压估算为（歧管绝压 − 大气压）÷ 100，单位 bar。负值表示歧管压力低于大气压。仅有歧管绝压时直接显示 kPa |
| 节气门开度 | `11`、`45` | 优先显示节气门位置，若车辆只报告相对位置则标明「相对节气门」。两者均以 % 显示，与油门踏板位置有别 |
| 发动机负荷 | `04` | ECU 计算的负荷百分比，独立于节气门开度 |
| 冷却液、机油、进气温度 | `05`、`5C`、`0F` | 分别显示 °C，缺少机油温度时保留横线 |
| 进气流量 | `10` | 质量流量，单位 g/s |
| 点火提前角 | `0E` | 带正负号的角度，单位 ° |
| 电压 | `42` | V。车辆未报告控制模块电压时，尝试用 `ATRV` 读取适配器输入电压，并标为「适配器电压」 |

## 连接异常

- **找不到设备**　核对适配器的连接类型。经典蓝牙设备需要先配对。BLE 设备须支持 FFF0（FFF1 通知、FFF2 写入）、FFE0（FFE1 双向）或 Nordic UART 串口布局。
- **连接后一直等待读数**　首次搜索车辆协议可能需要几十秒。若提示车辆未响应，请检查点火状态和接口，再尝试重连。
- **只有部分读数**　点击信息图标核对车辆报告的项目。不同发动机和 ECU 版本可能开放不同的数据。此版本不查询玛莎拉蒂或保时捷的私有诊断地址。
- **超时或中断**　检查供电、蓝牙距离或热点连接。确认适配器未被其他应用占用后重新连接。

## 实现与验证

[协议与连接代码](../app/src/main/java/com/example/racerstats/obd/)使用单条指令串行收发，等到 `>` 提示符才发送下一条。初始化 ELM327 后从 `0100` 开始查询支持位图，仅按续页标记读取 `0120` 和 `0140`。应答支持无帧头格式，以及 11 位和 29 位 OBD CAN 单帧。仅在帧头、单帧长度和请求项目匹配时接受 8 字节填充帧。车辆查询仅使用 Mode 01，不执行清码、编码或车辆控制。转速、车速、歧管压力、节气门和发动机负荷优先刷新，温度等项目轮询更新。数据无效或过期时清除相应显示。

[单元测试](../app/src/test/java/com/example/racerstats/obd/)覆盖分帧、位图、单位换算、无效样本和峰值。[连接测试](../app/src/androidTest/java/com/example/racerstats/ObdIntegrationTest.kt)和[仪表测试](../app/src/androidTest/java/com/example/racerstats/InstrumentsIntegrationTest.kt)覆盖配对提示、旋转、切页、断线、重置与换车。

开发时使用两台 Android 14 模拟器验证经典蓝牙 SPP 和 BLE FFF0。再通过本地 TCP 应答器切换到另一组支持位图，检查 9,000 rpm、95 kPa、相对节气门、缺少大气压、部分读数中断和连续无数据。**尚未使用实体 ELM327 与实车验证。**

参考资料包括 [ELM327 指令手册](https://www.elmelectronics.com/wp-content/uploads/2020/05/ELM327DSL.pdf)、[OBD-II 参数表](https://www.csselectronics.com/pages/obd2-pid-table-on-board-diagnostics-j1979)、[OBDLink CX 串口说明](https://support.obdlink.com/support/solutions/articles/43000746707-obdlink-cx-adapter-notes)和 [Android 蓝牙权限说明](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions)。
