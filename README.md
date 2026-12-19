# MCEEW · 倒计时增强版

[上游仓库](https://github.com/TenkyuChimata/MCEEW) · [本 fork Releases](https://github.com/ShiraiFyuya/MCEEW/releases) · [上游配置指南](docs/CONFIGURATION.zh-CN.md) · [上游多语言 README](README.zh-CN.md)

在 [TenkyuChimata/MCEEW](https://github.com/TenkyuChimata/MCEEW) **v2.11.0** 的基础上，为 Bukkit 服务器增加按玩家位置计算的 **S 波到达倒计时**，并补上时钟校正与 Velocity 代理统一定位。上游原有功能全部保留。

> 倒计时、烈度与预警级别均为估算模拟，仅供游戏/演示用途，不是真实地震预警，不能用于实际防灾避险。

## 本 fork 新增

### S 波倒计时（Bukkit）

按玩家 IP 定位 → 计算与震中的距离 → 用分段 S 波速度推算到达时刻 → BossBar 显示剩余秒数，强震时 Title 逐秒刷新，到达时给出提示。

- **多源支持**：JMA、四川、福建、CWA、CENC、重庆的 EEW 均可触发
- **烈度估算**：`I = a + b·M + c·ln(水平距离 + d)`，默认采用小米手机预警口径（a=2.941 b=1.363 c=-1.494 d=7），按玩家位置计算
- **过滤**：最小震级、最小烈度、基础最大距离，距离随震级放宽（M4 → 250 km … M10 → 6000 km）
- **盲区处理**：预计到达时刻已经过去时不发倒计时，直接提示"已到达"
- **音效**：默认用原版音效"滴滴"（无需资源包）；可选资源包中文语音报数，不装资源包也有声
- **权限**：`mceew.countdown`（默认 true），可用 `Countdown.permission-node` 改节点或留空关闭检查

### 服务器时钟校正

倒计时依赖服务器时钟。`ClockSync` 用 HTTP `Date` 头加请求往返中点估算服务器与网络的偏差，多次采样取中位数：

- 默认每 6 小时重校一次，可配 `Countdown.clock-sync.interval-hours`
- 往返超过 2 秒的样本丢弃，偏移钳制在 ±12 小时
- 同步失败沿用上一次偏移，从未成功则退回系统时钟
- 偏差达到 1 秒时在日志里输出 warning

### Velocity 代理统一定位

多子服网络里，如果每个子服都开在线定位，每个子服都会向腾讯地图 API 发请求。现在改为**代理统一查一次**，再经插件消息 `mceew:location` 下发给玩家所在子服：

- 代理端 `location` 段配置腾讯 key，玩家连接或切换子服时查一次；同一 IP 并发去重、单线程串行，结果按 IP 缓存（默认 24 小时）
- 子服 `Countdown.online-location.mode: "proxy"` 后不再发任何腾讯请求（加入预取、`fallback-location` 的 IP 预取全部跳过），只接收代理下发的定位
- 代理未启用或查询失败时，子服自动退回内置 ip2region 离线库

## 上游功能（v2.11.0）

- 多源地震预警：JMA（预报/警报）、四川、福建、CWA、CENC、重庆
- 地震信息查询（JMA / CENC）与 JMA 海啸、特殊地震信息
- 每个数据源可配置最低震度/烈度
- 精简的聊天通知，新增坐标、地区摘要、发布时间、预警编号等占位符
- 震度 Boss 栏（Spigot / Paper / Folia / Velocity），默认显示 30 秒、每人最多 3 条
- 通知渠道开关（聊天、标题、音效、Boss 栏）与权限控制
- 界面与配置注释多语言：`en` / `ja` / `zh-CN` / `zh-TW`

## 平台与要求

| 平台 | 构建产物 | Java | 本 fork 能力 |
| --- | --- | --- | --- |
| Spigot / Paper 1.13.2+、Folia 1.19.4+ | `MCEEW-<版本>.jar` | 11+ | 上游通知 + **倒计时** + 本地/代理定位 |
| Velocity 3.4.x / 3.5.x / 4.x | `MCEEW-Velocity-<版本>.jar` | 17+ / 21+ / 25+ | 上游通知 + **代理端统一定位** |
| BungeeCord / Waterfall 1.21 | `MCEEW-BungeeCord-<版本>.jar` | 11+ | 上游通知（无倒计时与定位桥） |

任务调度要求更高的 Java 版本时，以服务端/代理端的要求为准。Velocity 的 Boss 栏需要 Minecraft Java 版 1.9+，音效需要 1.19.3+。

从[本 fork 的 Releases](https://github.com/ShiraiFyuya/MCEEW/releases) 下载 JAR（倒计时构建的附件名通常带 `-countdown` 后缀；暂未发布的平台可按下方「构建」自行打包）。上游发布页的 JAR 不含本 fork 的新增功能。

## 安装

### 单服（Bukkit）

1. 停止服务器，把 Bukkit 版 JAR 放进 `plugins/`
2. 启动一次，生成 `plugins/MCEEW/config.yml`
3. 倒计时默认开启（`Countdown.enable: true`）；ip2region 离线库与城市坐标已内置在 JAR 中，无需手动放文件
4. 修改配置后执行 `/eew reload`

### 群组服（Velocity + 多个子服）

1. **代理端**安装 `MCEEW-Velocity-<版本>.jar`：负责群组地震通知，并在 `location` 段填写腾讯 key 统一定位下发
2. **每个子服**安装 `MCEEW-<版本>.jar`：负责倒计时，设置 `Countdown.online-location.mode: "proxy"`，本服不需要也不使用 key
3. 子服需要接通实时地震报文才能触发倒计时。若代理已经发送通知，请在子服把 `Action` 下的 `broadcast`、`list_broadcast`、`title`、`alert`、`bossbar`、`jma`、`cenc` 全部关掉，避免与代理重复通知
4. 重启或执行 `/eew reload`

> 推荐拓扑：**代理负责通知与定位，子服只负责倒计时**。两侧都需要是本 fork 的同版本构建，`mceew:location` 插件消息才能互通。

### 从旧版本升级

- 从上游 **2.10.0** 升级：Bukkit 会自动把配置从版本 10 迁移到 11，原文件备份为 `config.yml.v10.bak`；本 fork 的 `Countdown` 段保持不变
- 从本 fork 2.9.x 升级：沿用相同的迁移逻辑

## 倒计时配置

完整注释见 `config.yml` 的 `Countdown` 段。常用项：

```yaml
Countdown:
  enable: true
  permission-node: "mceew.countdown"   # 留空 = 不检查权限
  clock-sync:
    enable: true
    interval-hours: 6
    urls: ["https://www.baidu.com", "https://api.wolfx.jp"]
  min-magnitude: 4.0
  min-intensity: 1.0
  max-distance-km: 500
  max-distance-by-magnitude:
    - "4.0: 250"
    - "10.0: 6000"
  s-wave-speed:                       # 按震源距(km)分段的 S 波速度 (km/s)
    - "0-50: 3.6"
    - "300-10000: 4.5"
  intensity-attenuation:
    enable: true
    a: 2.941
    b: 1.363
    c: -1.494
    d: 7
  ip-db-path: "plugins/MCEEW/ip2region.xdb"   # 外部文件不存在时使用 JAR 内置副本
  online-location:
    enable: false                     # local 模式下的腾讯在线定位
    mode: "local"                     # local = 本服请求；proxy = 只接收 Velocity 下发的定位
    provider: "tencent"
    key: ""
    sk: ""                            # 新版 key 的签名密钥，可留空
    cache-hours: 24
  fallback-location: ""               # 定位失败时的兜底（城市名 / 纬度,经度 / IP）
```

### 定位顺序

1. 代理下发的定位缓存（proxy 模式）
2. 在线定位缓存（local 模式）
3. 内置 ip2region 离线库 + 城市坐标表
4. `fallback-location`

### 音效与资源包

倒计时音效有两种模式：

| `Countdown.sound.enable` | 效果 | 需要资源包 |
| --- | --- | --- |
| `false`（默认） | 原版音效"滴滴"：触发时按烈度连响，之后每秒一声，到达再强调 | 否 |
| `true` | 中文语音：触发时按烈度播预警音，随后逐秒报数 | **是** |

`enable: false` 时由 `vanilla-fallback` 决定是否降级到原版音效，设成 `false` 就是完全静音。要听资源包中文语音需要**同时**打开 `Countdown.sound.enable: true` 与 `Countdown.sound.announce.enable: true`（两项默认都是 `false`）；改完执行 `/eew reload` 即可生效。

**滴声随烈度**：资源包语音模式下仍然逐秒报数，数字后的间隔音按预估烈度分级——无感 / 微有感（<3）不插滴（`non`），有感（3~<4）插一声（`di`），有感以上（≥4）插两声（`didi`）。原版降级模式下，预估烈度低于 `Countdown.sound.tick-min-intensity`（默认 `3.0`）时只保留触发预警音与到达提示，不播逐秒"滴"声；设 `0` 可恢复始终逐秒。语音报数不受 `tick-min-intensity` 影响。

**可选资源包（二选一，事件都在 `yujing` 命名空间）**

| 资源包 | 适用 | 下载 |
| --- | --- | --- |
| `MCEEW-yujing-sounds-v1.2.zip` | 原版服务器 / 玩家手动 | [Releases · v2.10.0-countdown](https://github.com/ShiraiFyuya/MCEEW/releases/download/v2.10.0-countdown/MCEEW-yujing-sounds-v1.2.zip)（约 310 KB） |
| `MCEEW-yujing-sounds-CE-v2.0.0.zip` | CraftEngine | [Releases · v2.10.0-countdown](https://github.com/ShiraiFyuya/MCEEW/releases/download/v2.10.0-countdown/MCEEW-yujing-sounds-CE-v2.0.0.zip)（约 310 KB） |

- 内容：数字 `one` ~ `ten`、间隔音 `di` / `didi` / `non`、预警音 `tag0` ~ `tag4`，共 19 个音效（另含 `wu`）
- **命名空间**：统一为 `yujing`（`yujing:one` 等），配置默认 `namespace: "yujing"` 直接可用。旧版 v1.0 zip 注册在 `minecraft` 命名空间，继续用的话把 `namespace` 和 `announce` 键改成 `minecraft:` 即可
- **兼容性**：v1.2 使用新版 `pack.mcmeta` 写法（`min_format` / `max_format`，覆盖 1.13 ~ 26.4.1 的资源包格式），并修正了 v1.1 的声音路径（`yujing:` 前缀）；v1.1 在 26.4.1 上会显示不兼容/损坏，请换用 v1.2

安装：

1. **服务器资源包**（v1.2 zip）：放到服务器资源包目录，在 `server.properties` 的 `resource-pack=` 填它的直链
2. **玩家手动**（v1.2 zip）：放进 `.minecraft/resourcepacks/`，在游戏"选项 → 资源包"里启用
3. **CraftEngine**（CE zip）：解压到 `plugins/CraftEngine/resources/`（得到 `plugins/CraftEngine/resources/yujing/`，含 `pack.yml` 与 `configuration/sounds.yml`），重载或重启后由 CraftEngine 自动下发

CE 包与新版普通资源包用同一份配置：

```yaml
Countdown:
  sound:
    enable: true             # 启用资源包语音
    vanilla-fallback: true   # enable: false 时是否降级到原版音效；false = 完全静音
    namespace: "yujing"      # 两种包都用 yujing（旧版 v1.0 zip 才需要 minecraft）
    tick: "on"               # 逐秒报数开关：非空即启用（值本身不参与播放）
    tick-delay-seconds: 6.5  # 等预警音播完再开始报数
    tick-min-intensity: 3.0  # 原版降级滴声门槛：低于该值不播逐秒滴声（默认 3 = 无感、微有感不响）
    announce:
      enable: true
      "1": "yujing:tag0"     # 烈度 1 → tag0
      "2": "yujing:tag1"     # 烈度 2 → tag1
      "3": "yujing:tag2"     # 烈度 3-4 → tag2
      "4": "yujing:tag2"
      "5": "yujing:tag3"     # 烈度 5-6 → tag3
      "6": "yujing:tag3"
      "7": "yujing:tag4"     # 烈度 7+ → tag4
    volume: 1.0
    pitch: 1.0
```

> 资源包里的中文语音素材取自小米手机地震预警（MIUI），仅用于游戏内演示，不代表官方播报。

### 腾讯地图 key（可选）

申请地址：<https://lbs.qq.com/> → 控制台 → 应用管理 → 创建应用 → 添加 WebServiceAPI。配额以腾讯控制台为准；失败或超限时自动降级到离线定位，倒计时不受影响。多子服网络请只在代理端填写 key。

## 命令与权限

`/mceew` 是 `/eew` 的别名，玩家默认接收通知。

| 命令 | 可用对象 | 作用 |
| --- | --- | --- |
| `/eew` | 所有人 | 显示版本与帮助 |
| `/eew info jma`、`/eew info cenc` | 所有人 | 查看最新地震报告 |
| `/eew info tsunami` | 所有人 | 查看海啸状态 |
| `/eew info special [product]` | 所有人 | 查看特别地震信息 |
| `/eew test <source>` | 管理员 | 发送带测试标记的示例通知（固定历史示例，倒计时按原发震时间计算，会立即提示"已到达"） |
| `/eew test yibin77` | 管理员 | 宜宾 M7.7 动态测试（发震时间 = 当前 − 5 秒，可看到完整倒计时） |
| `/eew test region <省> [市] [区] <震级> [玩家名]` | 管理员 | 按内置城市坐标表模拟任意地区地震（当前 − 5 秒）；末尾加玩家名时只给该玩家倒计时、不广播通知 |
| `/eew test ip <ip>` | 管理员 | 调试腾讯在线 IP 定位（需开启 online-location 并填 key） |
| `/eew reload` | 管理员 | 应用配置修改 |

| 权限 | 默认 | 说明 |
| --- | --- | --- |
| `mceew.countdown` | true | 接收倒计时（BossBar / Title / 音效） |
| `mceew.notify.*` | true | 上游各数据源通知权限，见[配置指南](docs/CONFIGURATION.zh-CN.md) |
| `mceew.admin` | op | 代理端管理员 |

## 截图

| JMA 紧急地震速报 | CENC 地震信息 |
| --- | --- |
| [![JMA 最终报，最大预测震度 7，带预警区域摘要与坐标](docs/screenshots/jma-eew.png)](docs/screenshots/jma-eew.png) | [![CENC 正式测定报告，参考烈度 5，发震与发布时间分开显示](docs/screenshots/cenc-earthquake-information.png)](docs/screenshots/cenc-earthquake-information.png) |

更多截图见[上游仓库](https://github.com/TenkyuChimata/MCEEW#screenshots)。

## 数据来源与声明

- 地震数据来自 [Wolfx](https://wolfx.jp/) 等第三方聚合接口，不保证实时性与准确性
- IP 定位：腾讯位置服务、[ip2region](https://github.com/lionsoul2014/ip2region)（Apache-2.0）、GeoNames（CC BY 4.0）
- 烈度衰减公式参考小米手机地震预警的公开口径，播报分级按国家标准近似，非官方实现

## 构建

需要 JDK 21+ 与 Maven，在仓库根目录执行：

```bash
mvn clean package
```

各平台产物位于对应模块的 `target/` 目录（`mceew-bukkit/target/MCEEW-<版本>.jar`、`mceew-velocity/target/MCEEW-Velocity-<版本>.jar`、`mceew-bungeecord/target/MCEEW-BungeeCord-<版本>.jar`）。

## 许可与致谢

- 本项目基于 [TenkyuChimata/MCEEW](https://github.com/TenkyuChimata/MCEEW)，遵循 [GNU General Public License v3.0](LICENSE)
- 感谢上游作者与贡献者，以及 Wolfx 提供的地震数据接口
- 倒计时功能由本 fork 维护
