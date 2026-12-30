# 项目预览

这些图片来自赤弧在 Android 模拟器中的实际运行，展示深色界面与完整操作入口。赛道、位置和圈速来自合成测试数据，不代表真实驾驶成绩或手机定位精度。

## 1.3.1 横屏与双连接

<img src="screenshots/dragy-live.png" alt="横屏同时显示 Dragy Pro 定位和车况读数" width="780">

<img src="screenshots/dragy-fallback.png" alt="外接定位中断后切换为手机 GPS，车况连接保持" width="780">

两张图均使用独立的模拟蓝牙外设。实时页左侧为定位速度，右侧为 OBD 转速与车速。连接与回退规则见[双设备指南](dragy-pro.md)。

## 实时计时与成绩

| 实时仪表盘 | 圈速回顾 |
| --- | --- |
| <img src="screenshots/automatic-live.png" alt="自动计时状态、当前圈与 GPS 遥测" width="320"> | <img src="screenshots/automatic-review.png" alt="赛道成绩筛选与最佳圈" width="320"> |

实时页集中显示计时状态、当前圈、参考圈差值和 GPS 信息，主要操作固定在底部。回顾页按赛道或手动模式筛选，不会把不同赛道成绩混合计算为全局最佳。

<details>
<summary>查看手动计时与回顾</summary>

| 手动计时待机 | 手动过线记录 |
| --- | --- |
| <img src="screenshots/live.png" alt="尚未开启定位的手动计时页" width="300"> | <img src="screenshots/review.png" alt="手动模式过线测试记录" width="300"> |

</details>

## 仪表与配色

| 熔岩红演示 | 经典蓝牙配对提示 | 配色预览 |
| --- | --- | --- |
| <img src="screenshots/obd-portrait.png" alt="车速、转速、节气门与发动机负荷" width="260"> | <img src="screenshots/obd-connect.png" alt="常见蓝牙名称、配对码与连接方式" width="260"> | <img src="screenshots/skins.png" alt="四套配色的转速表预览" width="260"> |

在设置中可以切换熔岩红、脉冲紫、冰川蓝和夜赛黑金。横屏设置入口在左下角，竖屏在右上角。配色同步到四个页面，切换时保留当前页面与车况连接。

<img src="screenshots/obd-landscape.png" alt="车况横屏演示，左侧主仪表，右侧发动机参数" width="800">

车况截图使用演示模式及模拟适配器数据。接入实车后会重新探测传感器。缺失或过期的读数显示横线，车速、转速和压力的峰值保留到重置或本次连接结束。详见[车况与配对说明](ghibli-elm327.md)。

## 离线轨迹与比例尺

<img src="screenshots/track-active-landscape.png" alt="录制中的北向轨迹，白点是起点，圆环是最后一个已记录的点" width="780">

<img src="screenshots/track-local-gates-landscape.png" alt="两段合成轨迹与独立起终点，暂停期间的位移未连接" width="780">

<img src="screenshots/track-detail-landscape.png" alt="横屏赛道详情，含比例尺、高德看起点与计时入口" width="780">

## 赛道管理

| 赛道库 | 赛道详情 |
| --- | --- |
| <img src="screenshots/track-library.png" alt="已保存赛道与新建录制入口" width="320"> | <img src="screenshots/track-detail.png" alt="赛道信息、最佳圈和自动计时入口" width="320"> |

列表展示赛道名称、长度与创建信息。详情集中展示路线信息并提供带入当前赛道的自动计时入口。

## 录制与编辑

| 开始录制 | 本地计时线预览 | 赛道编辑 |
| --- | --- | --- |
| <img src="screenshots/track-recording.png" alt="GPS 录制入口和本地模式提示" width="260"> | <img src="screenshots/track-local-gates.png" alt="两段有效轨迹与生成的独立起终点线" width="260"> | <img src="screenshots/track-edit.png" alt="修改赛道名称并查看已有计时线" width="260"> |

以上截图使用未配置 Maps Key 的构建。中图展示两段合成轨迹，暂停处保留空隙，累计距离只包含录制的路段。选择「独立终点」后，绿色起点线和红色终点线分别横跨首尾路段。可重设计时线或保存后进入自动计时。

本地示意图朝上为北。需要在道路底图上手动设线时，按 [Maps / GPS 接入说明](maps-gps-integration.md) 配置 Key 并重新构建安装。

## 更新预览

先运行单元测试与设备回归，再在模拟器中打开对应页面截图。自动计时设备测试会生成实时和回顾截图。赛道测试使用合成轨迹，在 AndroidJUnitRunner 参数中加入 `-e trackOrientation landscape` 可验证横屏。更新截图时保持文件名一致，并同时检查 README 引用、窄屏布局、长赛道名和空状态。

公开截图仅使用测试数据，不包含真实密钥、个人位置或账号信息。构建和验证命令见 [README](../README.md)。
