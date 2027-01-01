# 车辆档案与转速条

## 第一次使用

<img src="screenshots/vehicle-profile-landscape.png" alt="横屏车况档案，左边选择发动机版本，右边预览原厂参数和手动红区" width="810">

1. 停车后打开 **车况**，点左上角的 **车辆档案** 或转速条。没有适配器时可以选择车型，再点 **预览仪表**。演示不会写入车辆绑定。
2. 需要自动切换时打开 **自动匹配**。开关立即生效，默认关闭。可以在连接 ELM327 之前或之后打开。
3. 从 **连接 ELM327** 选择已配对的经典蓝牙设备、BLE 或 Wi-Fi。若能读到新车的 VIN，左上角显示 **确认车型**。按原车动力版本选择，必要时填写仪表红区起点，点 **保存到本车**。
4. 下次连接同一辆车时，应用会在本机查找已确认的档案。换车时请断开旧连接再连接新车。不同车辆可以共用一个适配器。

保时捷 911（992）Carrera S 分为两套常见动力版本。确认原车的额定功率后，331 kW 选 992.1，353 kW 选 992.2。若参数对不上、动力系统改装过或版本不确定，请使用通用仪表。

## 转速参考

<img src="screenshots/vehicle-demo-landscape.png" alt="指挥中枢配色，模拟读数下的白色菱形、扭矩区间和红色转速标记" width="810">

| 原厂版本 | 扭矩参考 | 最大功率转速 | 原厂最高转速 |
| --- | --- | --- | --- |
| 2015 Ghibli 3.0 V6，330 PS / 243 kW | 超增压时 500 N·m，1750–4500 rpm | 5000 rpm | 待确认 |
| 992.1 Carrera S，450 PS / 331 kW | 530 N·m，2300–5000 rpm | 6500 rpm | 7500 rpm |
| 992.2 Carrera S，480 PS / 353 kW | 530 N·m，2200–6000 rpm | 6500 rpm | 7500 rpm |

- 上方色线是原厂扭矩参考区间。转速进入区间后线条加粗。Ghibli 330 的常规峰值扭矩在 4500 rpm，较宽的区间只适用于超增压条件。应用没有测量实际扭矩，也不会根据转速判断超增压是否已激活。
- 白色菱形标记最大功率对应的转速。转速条下方的短线单独标记本次连接测得的最高转速。
- 红色标记优先使用手动输入的红区起点。留空时，Carrera S 使用原厂最高转速，通用仪表不标红区。读数达到标记时转速数字变色。缺失读数会清除当前高亮，峰值记录不会变成红线。
- Ghibli 330 根据车主提供的表盘图片估读，默认从 **6500 rpm** 标红，表底固定 **8000 rpm**。这两个数只用于仪表显示，ECU 限转仍待确认。已有手动数值继续生效，清空后恢复表盘标记。手动输入超过表底时量程会扩展以容纳该标记。
- 通用仪表可按原车仪表输入 1500–16000 rpm 范围内的整数。Carrera S 的输入上限为 7500 rpm。实际限制可能随车辆状态改变，始终以原车仪表为准。无需拉高转速校准。应用不提供换挡指令或动态断油点预测。

<img src="screenshots/ghibli-dial-landscape.png" alt="Ghibli 330 的表盘标记、8000 rpm 表底与可选的手动红区" width="810">

## 识别失败和数据管理

- 识别使用 ELM327 的只读 `09 02` 请求，默认不发送。打开后每次连接最多查一次，独立于传感器轮询。支持标准三段 CAN 响应、单行完整数据、带 11 位或 29 位 CAN 帧头的三帧响应和旧协议五段响应。协议示例见 [ELM327 数据手册第 43 页](https://www.elmelectronics.com/wp-content/uploads/2017/01/ELM327DS.pdf#page=43)。
- 没有有效 VIN、数据不完整或响应冲突时显示 **手动选车**，可以继续使用当前车辆支持的仪表。若查询 VIN 超时，应用会关闭旧连接，跳过 VIN 重连一次。普通连接失败或读数中断不会触发无限重试。
- 自动匹配只查找用户确认过的车辆。应用将 VIN 与本次安装生成的随机盐一起计算 SHA-256，仅在本机保存对应识别码、车型、可选标记以及[工时和电压记录](engine-hours.md)。原始 VIN 不写入档案、圈速、日志或地图，不会提交到解码网站。车辆偏好文件已排除在 Android 应用备份和设备迁移规则之外。
- 关闭开关会停止匹配，已保存的档案和记录保留。当前车辆可选通用仪表并留空红区，再点 **解除本车绑定**，确认后删除本车档案及其工时、电压记录。点 **清除绑定** 并确认会删除所有已绑定车辆的档案和对应记录。未绑定记录、圈速和轨迹保留。

## 参考资料

- 玛莎拉蒂 [2015 年上海车展资料](https://www.media.stellantis.com/em-en/maserati/press/maserati-at-shanghai-auto-show-with-local-products-premieres)确认中国市场 330 匹 Ghibli 为后驱。[Ghibli 技术规格表](https://www.maserati.com/content/dam/maserati/international/Brochures/2016-06-11/ebrochure-maserati-ghibli-en.pdf#page=71)分别列出常规和超增压扭矩。原厂发布会中 [6500 rpm 的限转说明](https://www.media.stellantis.com/em-en/maserati/press/all-new-maserati-ghibli-premiering-in-shanghai)指向 S 版，未用于普通版。
- 保时捷 [992.1 中文动力说明](https://newsroom.porsche.com/zh/2019/technology/cn-porsche-911-carrera-type-992-powertrain-boxer-engine-16983.html)和 [992.1 Carrera S 技术表](https://newsroom.porsche.com/dam/jcr%3Ac96d5ec7-0422-48c9-941a-216511da809c/2020_911_Carrera_S_and_911_Carrera_4S_PDK_and_manual_transmission_US_specifications.pdf#page=1)。
- 保时捷 [992.2 Carrera S 公制参数](https://newsroom.porsche.com/dam/jcr%3A8df50fa9-d466-4df5-9de9-487dc403cfb4/Vehicle%20information%20911%20Carrera%20S%20S-GO%204005.pdf#page=9)和 [992.2 Carrera S 技术表](https://newsroom.porsche.com/dam/jcr%3Abfdc5085-68fd-4472-9a20-6ea1d0c8cf44/Type%20992.2%20911%20Carrera%20S%20and%20911%20Carrera%20S%20Cabriolet%20U.S.%20specifications.pdf#page=1)。
