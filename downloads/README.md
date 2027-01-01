# 赤弧 RED ARC 1.6.0 · Android 测试版

**[直接下载 RED ARC 1.6.0 APK（6.3 MB）](https://github.com/shaojun366/red-arc/raw/refs/heads/android-beta/downloads/RedArc-1.6.0.apk)**

[备用下载](https://raw.githubusercontent.com/shaojun366/red-arc/refs/heads/android-beta/downloads/RedArc-1.6.0.apk) · [SHA-256 校验值](SHA256SUMS) · [对应源码](https://github.com/shaojun366/red-arc/tree/12d7ba295ce8db86629791801b7b02ab0ce7bf61) · [验证记录](https://github.com/shaojun366/red-arc/blob/12d7ba295ce8db86629791801b7b02ab0ce7bf61/docs/verification-1.6.0.md)

适用于 Android 8.0 及以上。下载后打开 `RedArc-1.6.0.apk`，按系统提示安装。已安装同签名旧版的用户可直接覆盖。若提示签名冲突，请保留原应用和本地记录，避免卸载导致数据丢失。

## 第一次试用

1. 打开 **车况**，点右下角电压卡查看工时和历史。点电压旁的 **ⓘ** 看磷酸铁锂电瓶说明，离线也可查看。
2. 点转速条进入 **车辆档案**。未连接车辆时可预览 Ghibli 330、992.1 和 992.2 Carrera S，演示数据不写入工时记录。
3. 需要跨次累计时，开启 **自动匹配**，停车后连接 ELM327，确认车型并点 **保存到本车**。未绑定记录单独按次保留。仅在前台连接并持续收到有效运行转速时计时。
4. 在 **设置 → 界面皮肤** 选择配色。在 **设置 → 定位设备** 选择手机 GPS 或 Dragy Pro。

[工时与电压](https://github.com/shaojun366/red-arc/blob/12d7ba295ce8db86629791801b7b02ab0ce7bf61/docs/engine-hours.md) · [车辆档案](https://github.com/shaojun366/red-arc/blob/12d7ba295ce8db86629791801b7b02ab0ce7bf61/docs/vehicle-profiles.md) · [界面预览](https://github.com/shaojun366/red-arc/blob/12d7ba295ce8db86629791801b7b02ab0ce7bf61/docs/preview.md) · [ELM327 配对](https://github.com/shaojun366/red-arc/blob/12d7ba295ce8db86629791801b7b02ab0ce7bf61/docs/ghibli-elm327.md) · [定位与双设备](https://github.com/shaojun366/red-arc/blob/12d7ba295ce8db86629791801b7b02ab0ce7bf61/docs/dragy-pro.md)

## 安装包信息

版本代码 8，应用 ID 为 `com.example.racerstats`。本包关闭调试，沿用旧版的本地测试证书，供个人试用。在 Android 12L 和 14 模拟器完成测试，实际适配器和车辆的可用参数仍待验证。

安装包 SHA-256 为 `717dd716206a79975606f2d5eae48bca5060f9d9ebd9c3a0f3508a03f8dc7236`。

历史包保留 [1.4.0](https://github.com/shaojun366/red-arc/raw/refs/heads/android-beta/downloads/RedArc-1.4.0.apk) 和 [1.2 调试版](https://github.com/shaojun366/red-arc/raw/refs/heads/android-beta/downloads/RedArc-1.2-debug.apk)。
