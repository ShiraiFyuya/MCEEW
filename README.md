# MCEEW

[English](README.md) · [日本語](README.ja.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md)

MCEEW brings earthquake early warnings, earthquake reports and tsunami information
from Wolfx into Minecraft. Run it on a standalone server or send notifications
across a proxy network.

---

## 本 Fork 新增：玩家 S 波倒计时（地震预警）

> 在原版 MCEEW 基础上，为 **Bukkit 服务器**（Spigot/Paper/Folia）增加按玩家位置计算的地震 S 波到达倒计时：
> 定位玩家 → 按震中距推算 S 波到达时间 → BossBar / Title 显示剩余秒数。

### 功能特性

* **按玩家 IP 定位**，S 波到达倒计时（BossBar 进度条 / 强震 Title 每秒刷新）
* **在线 IP 定位增强（可选）**：腾讯位置服务，精确到区县并返回精确坐标；
  离线表（ip2region）只到城市级，在线定位失败自动降级，不影响倒计时
* **烈度衰减估算**：`I = a + b·M + c·ln(水平距离+d)`，按玩家位置算烈度（**与小米手机预警同口径**，
  默认 a=2.941 b=1.363 c=-1.494 d=7），显示实际估算值不虚高
* **分级措辞**：烈度 3 有感 / 4 明显 / 5 较强 / 6 强震 / 7 毁灭性，避免小题大做
* **智能过滤**：距离过滤随震级放宽（M4 → 250km … M10 → 6000km）、低烈度过滤、
  盲区兜底（近震中立即提示"已到达"）
* **倒计时声音**：默认用游戏自带音效"滴滴"（无需资源包，触发连响 + 逐秒滴 + 到达强调）；
  可选资源包中文语音报数（按国标蓝/黄/橙/红 + 逐秒报数），不装资源包也有声
* **多源支持**：日本 / 四川 / 福建 / 台湾 / 中国国家台网 / 重庆 的 EEW 均可触发

### 安装

1. 将 `MCEEW-x.y.z.jar` 放入 `plugins/`，启动一次生成配置
2. 将 [ip2region.xdb](https://github.com/lionsoul2014/ip2region) 放入 `plugins/MCEEW/ip2region.xdb`
   （离线定位数据源，约 10MB，城市级）

### 配置（config.yml → `Countdown` 段）

```yaml
Countdown:
  enable: true                    # 总开关（默认 true，新装即生效）
  min-magnitude: 4.0              # 低于该震级不提醒
  min-intensity: 1.0              # 玩家位置预估烈度低于该值不提醒
  max-distance-km: 500            # 基础最大提醒距离
  max-distance-by-magnitude:      # 距离随震级放宽
    - "4.0: 250"
    - "10.0: 6000"
  s-wave-speed:                   # S 波分段速度模型 (km/s)
    - "0-50: 3.6"
    - "300-10000: 4.5"
  intensity-attenuation:          # 烈度衰减系数
    enable: true
    a: 3.0
    b: 1.5
    c: -2.058
    d: 10
  ip-db-path: "plugins/MCEEW/ip2region.xdb"
  # 兜底位置（玩家定位不到时，如内网/局域网玩家）。三种格式任选：
  #   "城市名"（如 成都市）、"纬度,经度"（如 30.67,104.06）、
  #   "IP地址"（如 117.189.5.195，按该 IP 的在线/离线定位结果兜底，内网玩家即按服务器出口位置算）
  fallback-location: ""
  online-location:                # 在线 IP 定位增强（可选）
    enable: false
    provider: "tencent"
    key: ""                       # 腾讯位置服务 WebServiceAPI key
    sk: ""                        # 签名密钥（控制台"密钥管理"），带 sk 自动计算 sig
    cache-hours: 24               # 每 IP 缓存小时数（同 IP 一天只查一次）
  bossbar:                        # 文案/颜色/到达提示等，见 config.yml 内注释
    # ...
```

**腾讯 key 申请**：https://lbs.qq.com/ → 控制台 → 应用管理 → 创建应用 → 添加 WebServiceAPI。
个人开发者配额约 6000 次/天（各接口独立），本插件用量为"玩家数/天"，远低于配额；
配额满或失败时自动降级离线表，倒计时功能不受影响。

### 倒计时声音

两种模式（`Countdown.sound.enable` 切换）：

* **`enable: false`（默认）— 游戏自带音效"滴滴"，无需任何资源包**：触发时按烈度用原版音效
  连响（蓝 2 声 / 黄 3 声 / 橙 4 声 / 红 5 声），随后**每秒一声"滴"**，到达再强调一次。
  默认用 `block.note_block.pling`（音符盒叮声），可换 `vanilla-tick-key` / `vanilla-announce-key`
  改成任意原版音效（如 `ui.button.click`）。设 `vanilla-fallback: false` 恢复完全静音。
* **`enable: true` — 中文语音报数**：需玩家应用自定义资源包（见下），触发按烈度播国标
  蓝/黄/橙/红预警音（烈度 <3 蓝 / 3-4 黄 / 5-6 橙 / 7+ 红），预警音播完后**逐秒中文报数**。
  语音素材（数字 1~10、间隔音、预警音）随 `MCEEW-yujing-sounds` 资源包提供（Release 附件）。

```yaml
Countdown:
  sound:                    # 倒计时声音
    enable: false           # false=原版"滴滴"(无需资源包)  true=资源包中文语音
    vanilla-fallback: true  # enable:false 时的原版降级总开关; false=完全静音
    vanilla-tick-key: "minecraft:block.note_block.pling"     # 逐秒"滴"声
    vanilla-announce-key: "minecraft:block.note_block.pling" # 触发/到达预警音(按烈度连响)
    namespace: "yujing"     # 数字/间隔音事件的命名空间（换资源包改这里）
    tick: "yujing:tick"     # 逐秒中文报数开关：非空启用，留空 = 只播预警音
    tick-delay-seconds: 6.5 # 报数延迟：等预警音播完再开始（秒）
    announce:               # 触发时按烈度播放的预警音（资源包需含 tag0~tag4）
      enable: false
      "1": "yujing:tag0"    # 烈度1
      "3": "yujing:tag2"    # 烈度3-4
      "5": "yujing:tag3"    # 烈度5-6
      "7": "yujing:tag4"    # 烈度7+
    volume: 1.0
    pitch: 1.0
```

**资源包安装（二选一）**：

1. **CraftEngine 服务器**：把资源包作为 CE 包放入 `plugins/CraftEngine/resources/yujing/`
   （`pack.yml` + `configuration/sounds.yml` + `resourcepack/assets/minecraft/sounds/*.ogg`），
   重启后 CE 自动下发；
2. **普通服务器/手动**：把 `MCEEW-yujing-sounds-v1.0.zip` 放进服务器资源包目录或
   玩家 `.minecraft/resourcepacks/` 手动加载（结构为标准原版资源包）。

> 注：资源包的声音事件（`one~ten`/`non`/`di`/`didi`/`tag0~tag4`）由插件用
> `namespace:事件` 播放，命名空间与资源包一致即可，配置里可随时换。

### 新命令（OP）

| 命令 | 说明 |
|---|---|
| `/eew test region <省> [市] [区] <震级> [玩家名]` | 在指定地点模拟地震（如 `/eew test region 贵州省 贵阳市 开阳县 8.0`）。**末尾加玩家名则只发倒计时给该玩家，且跳过全局广播**（如 `... 8.0 Steve`） |
| `/eew test ip <ip>` | 调试在线 IP 定位，显示该 IP 的定位结果（如 `/eew test ip 117.189.5.195`） |
| `/eew test yibin77` | 动态时间的宜宾 M7.7 模拟（保证倒计时为正） |
| `/eew test cenc / cq / sc / ...` | 原版各源测试（全部在线玩家） |

### 定位优先级与工作机制

1. 玩家加入时**异步预取**在线 IP 定位（私有 IP 跳过，不浪费调用）
2. EEW 到达时按 `玩家在线定位缓存 → 离线表 → fallback(在线缓存 → 离线解析)` 取坐标
3. 震源距 = √(水平距离² + 深度²)，S 波到达时间 = 震源距 ÷ 分段速度
4. 烈度按衰减公式估算；本地烈度 ≥ 阈值（默认 3）走强震 Title（每秒刷新），否则走 BossBar

### 注意事项

* 倒计时依赖服务器时钟：`ETA = 发震时间 + 传播时间 − 服务器时钟`，请确保服务器开启 NTP 对时
* 与 CraftEngine 等发包拦截插件共存时，请先实测 Title/BossBar 是否被拦截
* 配置会被 MCEEW 自动规范化重写：改坏 YAML 会被"自动修复"并重置字段，
  改完务必确认 `Countdown.enable` 仍为 `true`
* 烈度衰减采用小米手机地震预警同口径公式（逆向自 MIUI 安全中心 CalcCountdown），播报分级按国家标准；游戏内提示够用，不等于官方正式播报


### 免责声明

* **仅供游戏娱乐**：本插件的倒计时、烈度、预警等级均为估算模拟（衰减公式/分级口径参考
  小米手机地震预警与国家标准的近似复刻），**不是真实的地震预警服务**，不能用于实际防灾避险。
* **数据源**：地震信息来自 Wolfx 等第三方聚合接口（见上"API Source"），不保证实时性、
  完整性与准确性；IP 定位使用腾讯位置服务及 ip2region/GeoNames 数据，存在误差。
  GeoNames 数据遵循 CC BY 4.0（© GeoNames contributors，https://www.geonames.org/），
  ip2region 遵循 Apache-2.0（https://github.com/lionsoul2014/ip2region）。
* **安全提醒**：如身处真实地震高风险区域，请以官方渠道（国家地震台网、手机系统地震预警等）
  为准，本插件**不能**替代任何真实预警手段。
* **使用风险**：本插件按"现状"提供，作者不对因使用造成的任何损失负责。生产服务器部署前请
  自行测试（建议先用 `/eew test region ... <玩家名>` 定向验证）。
* **上游与许可**：基于 TenkyuChimata/MCEEW（GPL-3.0）fork；本 fork 修改遵循原项目开源许可。


---

## Features

- **Earthquake early warnings** from JMA (forecasts and warnings), Sichuan, Fujian, CWA, CENC and Chongqing. CWA delivery depends on availability from Wolfx.
- **Earthquake information** from JMA and CENC. Players can read reports in chat or look up the latest one, including JMA's observed shaking and CENC's automatic or reviewed determination.
- **JMA tsunami information** with warnings, advisories, area changes and observations. **JMA special earthquake information** covers Nankai Trough and Hokkaido–Sanriku bulletins.
- **Minimum intensity** for seven feeds. Choose the minimum predicted, observed or reference intensity for each feed that supplies it. All thresholds are off by default.
- **Compact chat** puts the source, status and maximum shaking first. Typical reports use six to eight lines, with directional coordinates, local times and a short summary of affected areas or official comments when available.
- **Boss bars** on Spigot, Paper, Folia and Velocity show maximum predicted, observed or reference shaking. Each update refreshes the same bar. The defaults are 30 seconds and up to three bars per player.
- **Delivery controls** for chat, titles, sounds and boss bars. All supported channels start enabled. Use permissions and, on proxies, backend servers or groups to choose recipients.
- **Interface language** for command help, menus, queries, feedback and configuration comments. Choose English, Japanese, Simplified Chinese or Traditional Chinese. Notifications and official bulletins keep their original languages.

In-game notifications depend on the upstream feed and the server connection.
For emergency decisions, follow official warnings and local evacuation instructions.
[Wolfx data usage notes](https://wolfx.jp/en/docs/open-api)

## Downloads and requirements

Choose the JAR for the host that will send notifications.
[GitHub Releases](https://github.com/TenkyuChimata/MCEEW/releases) · [Modrinth](https://modrinth.com/plugin/mceew) · [SpigotMC (Bukkit edition)](https://www.spigotmc.org/resources/mceew-earthquake-early-warning.104549/)

| Platform | Release JAR | Java | Available channels |
| --- | --- | --- | --- |
| Spigot or Paper 1.13.2+, Folia 1.19.4+ | `MCEEW-2.11.0.jar` | 11+ for the plugin | Chat, title, sound, boss bar |
| Velocity 3.4.x, 3.5.x or 4.x | `MCEEW-Velocity-2.11.0.jar` | 17+ for 3.4.x, 21+ for 3.5.x, 25+ for 4.x | Chat, title, sound, boss bar |
| BungeeCord or the final Waterfall 1.21 release | `MCEEW-BungeeCord-2.11.0.jar` | 11+ for the plugin | Chat, title |

Use the Java version required by your server or proxy if it is higher. Velocity
boss bars require Java Edition 1.9 or newer. Velocity sound requires Java Edition
1.19.3 or newer and a connection to a backend server.

## Installation and upgrade

1. Stop the server or proxy. Place the matching JAR in its `plugins/` directory, replacing the old JAR on upgrade. **For network-wide alerts, install MCEEW on the proxy only.** A second copy on a backend can send duplicate notifications.
2. Start the host. The configuration file is `plugins/MCEEW/config.yml` on Bukkit and BungeeCord/Waterfall, or `plugins/mceew/config.yml` on Velocity.
3. Choose your sources and notification settings. Leave [`language: auto`](docs/CONFIGURATION.md#language) to use the JVM locale with English as the fallback, or set `language` to `en`, `ja`, `zh-CN` or `zh-TW`.
4. Run `/eew reload` to apply changes. Use `/eew info jma` to read the latest report or `/eew test alert` to send players a marked example.

**Upgrading from 2.10.0.** Bukkit saves `config.yml.v10.bak` and migrates
the file from version 10 to 11. Velocity and BungeeCord/Waterfall keep version 1.
All editions add `language: auto` and preserve custom templates.

Boss bars are enabled on upgrade, even with chat muted. To turn them off by
default, set `bossbar: false` under `Action` on Bukkit or under `defaults`
inside `notifications` on Velocity. Check any Velocity source and backend
overrides too. See the [configuration examples](docs/CONFIGURATION.md#boss-bars).

## Commands and permissions

`/mceew` is an alias for `/eew`. Players receive notifications by default.

| Command | Who can use it | What it does |
| --- | --- | --- |
| `/eew` | Everyone | Shows the plugin version and command help |
| `/eew info jma`, `/eew info cenc` | Everyone | Shows the latest earthquake report from that source |
| `/eew info tsunami` | Everyone | Shows the tsunami status and affected coasts, or tells you when current information is unavailable |
| `/eew info special [product]` | Everyone | Lists dated special earthquake bulletins. Add a product code to read its official text |
| `/eew test <source>` | Admins | Sends a marked example to players. Use `/eew test` to list the available examples |
| `/eew reload` | Admins | Applies changes to `config.yml` |

Use the console or an operator account for test and reload on Bukkit. Grant
`mceew.admin` to proxy administrators. The configuration guide lists the
per-source notification permissions and proxy targeting rules.

## Screenshots

These Minecraft Java 1.21.11 screenshots show local replays of Wolfx reports
in a single-player demo world with the chat window closed. The colored bar
shows shaking on the named source’s scale. Its length stays steady between
updates. Select a screenshot to see it at full size.

| JMA early warning | CENC earthquake information |
| --- | --- |
| [![JMA final warning with the predicted maximum of 7, a summary of warning areas and coordinates](docs/screenshots/jma-eew.png)](docs/screenshots/jma-eew.png) | [![Reviewed CENC report with reference intensity 5 and separate origin and issue times](docs/screenshots/cenc-earthquake-information.png)](docs/screenshots/cenc-earthquake-information.png) |

<details>
<summary>Other warnings, observations and special bulletins</summary>

| Sichuan early warning | Chongqing early warning |
| --- | --- |
| [![Sichuan warning with predicted intensity 6 and no depth estimate](docs/screenshots/sichuan-eew.png)](docs/screenshots/sichuan-eew.png) | [![Chongqing warning with predicted intensity 6, depth and coordinates](docs/screenshots/chongqing-eew.png)](docs/screenshots/chongqing-eew.png) |

| Fujian early warning | CWA early warning |
| --- | --- |
| [![Fujian magnitude 3.1 warning without an intensity bar](docs/screenshots/fujian-eew.png)](docs/screenshots/fujian-eew.png) | [![CWA warning with predicted intensity 2 and the warning ID](docs/screenshots/cwa-eew.png)](docs/screenshots/cwa-eew.png) |

| CENC early warning | JMA earthquake information |
| --- | --- |
| [![CENC early warning with predicted intensity 6 and magnitude 4.4](docs/screenshots/cenc-eew.png)](docs/screenshots/cenc-eew.png) | [![JMA report of observed shindo 1 with the official tsunami comment](docs/screenshots/jma-earthquake-information.png)](docs/screenshots/jma-earthquake-information.png) |

| JMA tsunami warning | JMA special earthquake information |
| --- | --- |
| [![Tsunami warning naming affected coasts with forecast height and first wave time](docs/screenshots/jma-tsunami.png)](docs/screenshots/jma-tsunami.png) | [![Routine Nankai Trough explanation with the command for the full bulletin](docs/screenshots/jma-special-earthquake.png)](docs/screenshots/jma-special-earthquake.png) |

</details>

## bStats

[![Bukkit usage](https://bstats.org/signatures/bukkit/MCEEW.svg)](https://bstats.org/plugin/bukkit/MCEEW/17261)

[![Velocity usage](https://bstats.org/signatures/velocity/MCEEW.svg)](https://bstats.org/plugin/velocity/MCEEW/33363)

[![BungeeCord and Waterfall usage](https://bstats.org/signatures/bungeecord/MCEEW.svg)](https://bstats.org/plugin/bungeecord/MCEEW/33371)

## Building

With Maven and JDK 25, run `mvn clean verify` from the repository root. The
release JARs are in each platform module's `target/` directory.

## License

[GNU General Public License v3.0](LICENSE)
