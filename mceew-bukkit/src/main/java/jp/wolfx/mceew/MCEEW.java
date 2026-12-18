package jp.wolfx.mceew;

import jp.wolfx.mceew.countdown.CountdownManager;
import jp.wolfx.mceew.location.LocationBridgeMessage;
import jp.wolfx.mceew.scheduler.PlatformScheduler;
import jp.wolfx.mceew.websocket.WebSocketConnectionManager;
import org.bukkit.command.Command;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bstats.bukkit.Metrics;

import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.util.Hashtable;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class MCEEW extends JavaPlugin implements Listener, org.bukkit.command.TabCompleter {
    private static final HttpClient client = HttpClient.newHttpClient();

    private String version;
    private PlatformScheduler platformScheduler;
    private WebSocketConnectionManager webSocketManager;
    private Metrics metrics;
    private final EarthquakeInfoCache earthquakeInfoCache = new EarthquakeInfoCache();
    private BukkitMceewRuntime runtime;
    private BukkitNotificationDispatcher notificationDispatcher;
    private BukkitMceewCommand commandHandler;
    /** 地震倒计时（S 波到达预估 + BossBar + 音效）。 */
    private CountdownManager countdownManager;

    @Override
    public void onEnable() {
        version = getDescription().getVersion();
        platformScheduler = PlatformScheduler.create(this);
        notificationDispatcher = new BukkitNotificationDispatcher(platformScheduler, getLogger());
        getServer().getPluginManager().registerEvents(notificationDispatcher, this);
        runtime = new BukkitMceewRuntime(earthquakeInfoCache, notificationDispatcher);
        ConfigManager configManager = ConfigManager.forPlugin(this);
        WebSocketConnectionManager.DelayScheduler delays = (task, delay, unit) ->
                platformScheduler.runAsyncDelayed(task, delay, unit)::cancel;
        runtime.monitorTsunamiDeadlines(delays);
        webSocketManager = new WebSocketConnectionManager(
                listener -> client.newWebSocketBuilder()
                        .buildAsync(URI.create("wss://ws-api.wolfx.jp/all_eew"), listener),
                delays,
                runtime::handleWebSocketMessage,
                runtime::connectionChanged,
                getLogger(),
                5,
                TimeUnit.SECONDS
        );
        BukkitConfigurationReloader configurationReloader = new BukkitConfigurationReloader(
                configManager::prepareConfig,
                this::reloadConfig,
                () -> {
                    runtime.applyConfiguration(getConfig());
                    // 倒计时模块也随 /eew reload 重新读取配置（之前只在 onEnable 加载一次）
                    CountdownManager manager = countdownManager;
                    if (manager != null) {
                        manager.shutdown();
                        manager.load();
                    }
                },
                getLogger());
        commandHandler = new BukkitMceewCommand(
                version, runtime, configurationReloader, webSocketManager::restart);
        if (!configurationReloader.prepareAndApply()) {
            throw new IllegalStateException("Unable to prepare MCEEW configuration");
        }
        getLogger().info(platformScheduler.isFolia()
                ? "Using Folia API for scheduler."
                : "Using Bukkit API for scheduler.");
        countdownManager = new CountdownManager(this, platformScheduler);
        countdownManager.load();
        runtime.attachCountdown(countdownManager);
        getServer().getPluginManager().registerEvents(this, this);
        // Velocity 代理下发的 IP 定位（mceew:location）：proxy 模式下子服不再自己请求腾讯 API
        getServer().getMessenger().registerIncomingPluginChannel(this, LocationBridgeMessage.CHANNEL,
                new PluginMessageListener() {
                    @Override
                    public void onPluginMessageReceived(String channel, org.bukkit.entity.Player player, byte[] message) {
                        CountdownManager manager = countdownManager;
                        if (manager != null) manager.acceptProxyLocation(message);
                    }
                });
        webSocketManager.start();
        platformScheduler.runAsync(this::updater);
        try {
            metrics = new Metrics(this, 17261);
        } catch (RuntimeException error) {
            getLogger().log(Level.WARNING, "Unable to initialize bStats metrics.", error);
        }
    }

    /** 玩家加入时异步预取在线 IP 定位（缓存命中后 EEW 即可用区县级坐标）。 */
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (countdownManager != null) {
            countdownManager.prefetchPlayerLocation(event.getPlayer());
        }
    }

    private String fetchVersionFromDnsTxt() throws Exception {
        Hashtable<String, String> env = new Hashtable<>();
        env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
        DirContext ctx = new InitialDirContext(env);

        Attributes attrs;
        try {
            attrs = ctx.getAttributes("mceew.wolfx.jp", new String[]{"TXT"});
        } finally {
            ctx.close();
        }
        Attribute txt = attrs.get("TXT");
        if (txt == null || txt.size() == 0) return null;

        for (int i = 0; i < txt.size(); i++) {
            String record = String.valueOf(txt.get(i));

            record = record.replace("\"", "").trim();

            int idx = record.indexOf("version=");
            if (idx >= 0) {
                String v = record.substring(idx + "version=".length()).trim();

                int cut = v.indexOf(' ');
                if (cut > 0) v = v.substring(0, cut);
                cut = v.indexOf(';');
                if (cut > 0) v = v.substring(0, cut);

                v = v.replaceAll("[^0-9.]", "");
                return v;
            }
        }
        return null;
    }

    private int compareSemver(String a, String b) {
        int[] av = parseSemver(a);
        int[] bv = parseSemver(b);

        int n = Math.max(av.length, bv.length);
        for (int i = 0; i < n; i++) {
            int ai = i < av.length ? av[i] : 0;
            int bi = i < bv.length ? bv[i] : 0;
            if (ai != bi) return Integer.compare(ai, bi);
        }
        return 0;
    }

    private int[] parseSemver(String v) {
        if (v == null) return new int[]{0, 0, 0};
        v = v.trim();

        v = v.replaceAll("[^0-9.]", "");
        if (v.isEmpty()) return new int[]{0, 0, 0};

        String[] parts = v.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i].isEmpty() ? "0" : parts[i]);
            } catch (NumberFormatException e) {
                out[i] = 0;
            }
        }
        return out;
    }

    private void updater() {
        try {
            String apiVersion = fetchVersionFromDnsTxt();
            if (apiVersion == null || apiVersion.isBlank()) {
                throw new IOException("Empty version from DNS TXT");
            }

            String localVersion = version.replaceAll("-b.*", "");

            int cmp = compareSemver(apiVersion, localVersion);

            if (cmp > 0) {
                getLogger().warning(runtime.language().text("update.available", apiVersion,
                        "https://www.spigotmc.org/resources/mceew-earthquake-early-warning.104549/"));
            } else {
                getLogger().info(runtime.language().text("update.current", version));
            }

        } catch (Exception e) {
            getLogger().warning(runtime.language().text("update.failed"));
            getLogger().warning(String.valueOf(e));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return commandHandler.execute(sender, args);
    }

    @Override
    public java.util.List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return filterTab(java.util.Arrays.asList("test", "info", "reload"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("test")) {
            return filterTab(java.util.Arrays.asList("forecast", "alert", "sc", "fj", "cwa", "cenc", "cq",
                    "yibin77", "tsunami", "special", "region", "ip"), args[1]);
        }
        // /eew test region <省> [市] [区] <震级> [玩家名]
        if (args.length >= 3 && args[0].equalsIgnoreCase("test") && args[1].equalsIgnoreCase("region")) {
            if (countdownManager == null) return null;
            String last = args[args.length - 1];
            if (args.length == 3) return countdownManager.tabProvinces(last);
            if (args.length == 4) return countdownManager.tabCities(args[2], last);
            if (args.length == 5) return countdownManager.tabDistricts(args[3], last);
            return java.util.Collections.emptyList();
        }
        if (args.length >= 3 && args[0].equalsIgnoreCase("test") && args[1].equalsIgnoreCase("ip")) {
            return java.util.Collections.emptyList();
        }
        return null;
    }

    private static java.util.List<String> filterTab(java.util.List<String> candidates, String prefix) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String c : candidates) {
            if (prefix == null || prefix.isEmpty() || c.toLowerCase().startsWith(prefix.toLowerCase())) {
                out.add(c);
            }
        }
        return out;
    }

    @Override
    public void onDisable() {
        if (webSocketManager != null) {
            webSocketManager.stop();
            runtime.stopTsunamiDeadlines();
        }
        if (countdownManager != null) {
            countdownManager.shutdown();
            countdownManager = null;
        }
        if (platformScheduler != null) {
            notificationDispatcher.close();
            platformScheduler.cancelTasks();
        }
        if (metrics != null) {
            metrics.shutdown();
            metrics = null;
        }
    }
}
