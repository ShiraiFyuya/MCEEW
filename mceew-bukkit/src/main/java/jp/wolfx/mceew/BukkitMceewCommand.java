package jp.wolfx.mceew;

import jp.wolfx.mceew.i18n.CommandHelp;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.jma.JmaBulletin;
import jp.wolfx.mceew.notification.EewExample;
import jp.wolfx.mceew.notification.NotificationSource;
import jp.wolfx.mceew.countdown.CountdownManager;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Objects;

/** Implements the existing Bukkit command behavior without requiring a JavaPlugin instance. */
final class BukkitMceewCommand {
    private final String version;
    private final BukkitMceewRuntime runtime;
    private final BukkitConfigurationReloader configurationReloader;
    private final Runnable restartWebSocket;

    BukkitMceewCommand(
            String version,
            BukkitMceewRuntime runtime,
            BukkitConfigurationReloader configurationReloader,
            Runnable restartWebSocket
    ) {
        this.version = Objects.requireNonNull(version, "version");
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.configurationReloader = Objects.requireNonNull(
                configurationReloader, "configurationReloader");
        this.restartWebSocket = Objects.requireNonNull(restartWebSocket, "restartWebSocket");
    }

    private void sendTestHelp(CommandSender sender) {
        CommandHelp.TEST.send(runtime.language(), sender::sendMessage);
        sender.sendMessage("§a[MCEEW] §3/eew test yibin77§a - Send Yibin M7.7 test.");
        sender.sendMessage("§a[MCEEW] §3/eew test ip <ip>§a - Test online IP location (e.g. /eew test ip 117.189.5.195).");
        sender.sendMessage("§a[MCEEW] §3/eew test region <省> [市] [区] <震级> [玩家名]§a - Simulate quake at a region (e.g. /eew test region 四川省 成都市 武侯区 7.0 ; 末尾加玩家名只发给他: /eew test region 贵州省 贵阳市 开阳县 8.0 baiyuxiang12).");
    }

    boolean execute(CommandSender sender, String[] args) {
        if (args.length == 0) {
            Language language = runtime.language();
            sender.sendMessage(language.text("command.version", version));
            CommandHelp.ROOT.send(language, sender::sendMessage);
            return true;
        } else if (args[0].equalsIgnoreCase("reload") && sender.isOp()) {
            if (!configurationReloader.prepareAndApply()) {
                sender.sendMessage(runtime.language().text("reload.bukkitFailed"));
                return true;
            }
            restartWebSocket.run();
            sender.sendMessage(runtime.language().text("reload.success"));
            return true;
        } else if (args[0].equalsIgnoreCase("info")) {
            if (args.length == 2 || (args.length == 3 && args[1].equalsIgnoreCase("special"))) {
                NotificationSource source = JmaBulletin.commandSource(args[1]);
                if (source != null) {
                    sender.sendMessage(runtime.bulletinInformation(source, args.length == 3 ? args[2] : ""));
                    return true;
                }
                if (args[1].equalsIgnoreCase("jma")) {
                    sender.sendMessage(runtime.earthquakeInfo(false));
                    return true;
                } else if (args[1].equalsIgnoreCase("cenc")) {
                    sender.sendMessage(runtime.earthquakeInfo(true));
                    return true;
                }
            } else {
                CommandHelp.INFO.send(runtime.language(), sender::sendMessage);
                return true;
            }
        } else if (args[0].equalsIgnoreCase("test") && sender.isOp()) {
            if (args.length == 1) {
                sendTestHelp(sender);
                return true;
            }
            if (args.length == 2) {
                NotificationSource source = JmaBulletin.commandSource(args[1]);
                if (source != null) {
                    runtime.deliverBulletin(JmaBulletin.test(source));
                    return true;
                }
                EewExample example = EewExample.forCommand(args[1]);
                if (example != null) {
                    runtime.eewTest(example);
                    return true;
                }
                if (args[1].equalsIgnoreCase("yibin77")) {
                    runtime.eewTestYibin77();
                    return true;
                }
                sendTestHelp(sender);
                return true;
            } else if (args[1].equalsIgnoreCase("ip") && args.length == 3) {
                CountdownManager manager = runtime.countdown();
                if (manager == null) {
                    sender.sendMessage("§c[MCEEW] Countdown module is not loaded.");
                    return true;
                }
                final String ip = args[2];
                sender.sendMessage("§a[MCEEW] 查询在线定位: " + ip + " ...");
                manager.lookupIpAsync(ip, r -> {
                    if (r == null) {
                        sender.sendMessage("§c[MCEEW] 在线定位失败或未启用"
                                + "（检查 Countdown.online-location 的 enable 与 key）");
                    } else {
                        sender.sendMessage("§a[MCEEW] 在线定位结果: " + r);
                    }
                });
                return true;
            } else if (args[1].equalsIgnoreCase("region") && args.length >= 4) {
                // /eew test region <省> [市] [区] <震级> [玩家名]
                // 最后一个参数非数字时视为玩家名，模拟只发给该玩家（不打扰其他人）
                double mag;
                String playerName = null;
                int lastIdx;
                try {
                    mag = Double.parseDouble(args[args.length - 1]);
                    lastIdx = args.length - 1;
                } catch (NumberFormatException e) {
                    if (args.length < 5) {
                        sender.sendMessage("§c[MCEEW] 用法: /eew test region <省> [市] [区] <震级> [玩家名]");
                        return true;
                    }
                    playerName = args[args.length - 1];
                    try {
                        mag = Double.parseDouble(args[args.length - 2]);
                    } catch (NumberFormatException e2) {
                        sender.sendMessage("§c[MCEEW] 震级格式错误: " + args[args.length - 2]);
                        return true;
                    }
                    lastIdx = args.length - 2;
                }
                int parts = lastIdx - 2;
                if (parts < 1 || parts > 3) {
                    sender.sendMessage("§c[MCEEW] 地区名最多 3 个: 省 市 区");
                    return true;
                }
                String province = null, city = null, district = null;
                StringBuilder region = new StringBuilder();
                for (int i = 2; i < lastIdx; i++) {
                    region.append(args[i]);
                    if (i == 2) province = args[i];
                    if (i == 3) city = args[i];
                    if (i == 4) district = args[i];
                }
                Player target = null;
                if (playerName != null) {
                    target = Bukkit.getPlayerExact(playerName);
                    if (target == null || !target.isOnline()) {
                        sender.sendMessage("§c[MCEEW] 玩家 " + playerName + " 不在线");
                        return true;
                    }
                }
                CountdownManager manager = runtime.countdown();
                double[] coords = manager != null
                        ? manager.resolveRegion(province, city, district)
                        : null;
                if (coords == null) {
                    sender.sendMessage("§c[MCEEW] 未找到地区坐标: " + region
                            + "（试试不带\"省/市/区\"后缀、或只用 区名/市名）");
                    return true;
                }
                if (mag <= 0) {
                    sender.sendMessage("§c[MCEEW] 震级必须大于 0");
                    return true;
                }
                runtime.eewTestRegion(coords[0], coords[1], mag, region.toString(), target);
                sender.sendMessage("§a[MCEEW] 已模拟震中: " + region + " (M" + mag + ") @ "
                        + String.format("%.3f", coords[0]) + ", " + String.format("%.3f", coords[1])
                        + (target != null ? " §7(仅发送给 " + target.getName() + ")" : ""));
                return true;
            } else {
                sendTestHelp(sender);
                return true;
            }
        }
        return false;
    }
}
