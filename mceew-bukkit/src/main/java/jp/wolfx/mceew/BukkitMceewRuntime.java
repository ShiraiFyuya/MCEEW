package jp.wolfx.mceew;

import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.Objects;
import jp.wolfx.mceew.format.EarthquakeTimeFormatter;
import jp.wolfx.mceew.format.LegacyTextFormatter;
import jp.wolfx.mceew.countdown.CountdownManager;
import jp.wolfx.mceew.i18n.Language;
import jp.wolfx.mceew.jma.JmaBulletin;
import jp.wolfx.mceew.message.JmaEewEvent;
import jp.wolfx.mceew.message.RegionalEewEvent;
import jp.wolfx.mceew.message.MinimumIntensity;
import jp.wolfx.mceew.message.RealtimeEewEvent;
import jp.wolfx.mceew.notification.EewExample;
import jp.wolfx.mceew.notification.NotificationIntentFactory;
import jp.wolfx.mceew.notification.NotificationProfile;
import jp.wolfx.mceew.notification.NotificationSource;
import jp.wolfx.mceew.websocket.WebSocketConnectionManager.DelayScheduler;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** Publishes complete configuration snapshots to command, WebSocket and scheduler threads. */
final class BukkitMceewRuntime {
    private final EarthquakeInfoCache earthquakeInfoCache;
    private final WolfxMessageProcessor processor;
    private final BukkitNotificationDispatcher notificationDispatcher;
    private volatile Settings settings;
    /** 地震倒计时（可空：未启用时完全不参与）。 */
    private CountdownManager countdown;

    BukkitMceewRuntime(EarthquakeInfoCache cache, BukkitNotificationDispatcher dispatcher) {
        earthquakeInfoCache = Objects.requireNonNull(cache);
        processor = new WolfxMessageProcessor(cache, null, EarthquakeTimeFormatter::isFresh);
        notificationDispatcher = Objects.requireNonNull(dispatcher);
    }

    /** 由插件主类注入倒计时管理器；传 null 表示停用。 */
    void attachCountdown(CountdownManager manager) {
        countdown = manager;
    }

    synchronized void applyConfiguration(FileConfiguration configuration) {
        Settings next = new Settings(configuration);
        notificationDispatcher.configureBossBars(configuration.getBoolean("Action.bossbar", true),
                positiveInteger(configuration, "BossBar.duration_seconds"),
                positiveInteger(configuration, "BossBar.max_per_player"));
        settings = next;
        // Bukkit reconnects after reload. The next verified snapshot announces any newly enabled alert.
        if (!settings.policy.bulletinEnabled(NotificationSource.JMA_TSUNAMI)) {
            processor.configureTsunamiNotifications(settings.policy);
        }
    }

    private static int positiveInteger(FileConfiguration config, String path) {
        if (!config.isInt(path) || config.getInt(path) <= 0) {
            throw new IllegalArgumentException(path + " must be a positive integer");
        }
        return config.getInt(path);
    }

    Language language() {
        Settings current = settings;
        return current == null ? Language.resolve("auto") : current.language;
    }

    private static final class Settings {
        final Language language;
        final WolfxMessageProcessor.ProcessingPolicy policy;
        final String timeFormat;
        final boolean broadcast;
        final boolean listBroadcast;
        final boolean title;
        final boolean alert;
        final EnumMap<NotificationSource, BulletinChannels> bulletinChannels = new EnumMap<>(NotificationSource.class);
        final boolean jmaList;
        final boolean cencList;
        final String jmaTemplate;
        final String cencTemplate;
        final EnumMap<NotificationSource, NotificationProfile> profiles = new EnumMap<>(NotificationSource.class);

        Settings(FileConfiguration config) {
            language = Language.resolve(config.get("language"));
            timeFormat = Objects.requireNonNull(config.getString("time_format"));
            DateTimeFormatter.ofPattern(timeFormat);
            Object minimums = config.get(MinimumIntensity.CONFIG_KEY, null);
            if (minimums instanceof ConfigurationSection) {
                minimums = ((ConfigurationSection) minimums).getValues(false);
            }
            policy = new WolfxMessageProcessor.ProcessingPolicy(
                    config.getBoolean("enable_jp"), config.getBoolean("enable_sc"),
                    config.getBoolean("enable_fj"), config.getBoolean("enable_cwa"),
                    config.getBoolean("enable_cenceew"), config.getBoolean("enable_cq"), timeFormat,
                    MinimumIntensity.fromConfig(minimums), config.getBoolean("enable_jma_tsunami", true),
                    config.getBoolean("enable_jma_special_eq", true));
            broadcast = config.getBoolean("Action.broadcast");
            listBroadcast = config.getBoolean("Action.list_broadcast", true);
            title = config.getBoolean("Action.title");
            alert = config.getBoolean("Action.alert");
            jmaList = config.getBoolean("Action.jma");
            cencList = config.getBoolean("Action.cenc");
            jmaTemplate = template(config, "Message.Jma.broadcast");
            cencTemplate = template(config, "Message.Cenc.broadcast");
            addBulletin(config, NotificationSource.JMA_TSUNAMI, "Tsunami");
            addBulletin(config, NotificationSource.JMA_SPECIAL_EQ, "SpecialEarthquake");
            profiles.put(NotificationSource.JMA_ALERT, profile(config, "Alert"));
            profiles.put(NotificationSource.JMA_FORECAST, profile(config, "Forecast"));
            profiles.put(NotificationSource.SICHUAN_EEW, profile(config, "Sichuan"));
            profiles.put(NotificationSource.FUJIAN_EEW, profile(config, "Fjea"));
            profiles.put(NotificationSource.CWA_EEW, profile(config, "Cwa"));
            profiles.put(NotificationSource.CENC_EEW, profile(config, "CencEEW"));
            profiles.put(NotificationSource.CHONGQING_EEW, profile(config, "Chongqing"));
        }

        private void addBulletin(FileConfiguration config, NotificationSource source, String key) {
            profiles.put(source, profile(config, key));
            bulletinChannels.put(source, new BulletinChannels(config, key));
        }

        private static String template(FileConfiguration config, String path) {
            return LegacyTextFormatter.legacyColors(Objects.requireNonNull(config.getString(path), path));
        }

        private static NotificationProfile profile(FileConfiguration config, String name) {
            String message = "Message." + name;
            String sound = "Sound." + name;
            return new NotificationProfile(template(config, message + ".broadcast"),
                    template(config, message + ".title"), template(config, message + ".subtitle"),
                    config.getString(sound + ".type"), config.getDouble(sound + ".volume"),
                    config.getDouble(sound + ".pitch"));
        }
    }

    private static final class BulletinChannels {
        final boolean broadcast;
        final boolean title;
        final boolean sound;

        BulletinChannels(FileConfiguration config, String key) {
            String path = "Action." + key + ".";
            broadcast = config.getBoolean(path + "broadcast", true);
            title = config.getBoolean(path + "title", true);
            sound = config.getBoolean(path + "alert", true);
        }
    }

    void monitorTsunamiDeadlines(DelayScheduler scheduler) {
        processor.monitorTsunamiDeadlines(scheduler, result -> result.bulletins().forEach(this::deliverBulletin));
    }

    void stopTsunamiDeadlines() {
        processor.stopTsunamiDeadlines();
    }

    void connectionChanged(boolean open) {
        processor.connectionChanged(open);
    }

    String bulletinInformation(NotificationSource source, String product) {
        Settings current = settings;
        return processor.bulletinInformation(source, current.timeFormat, product, current.language);
    }

    void deliverBulletin(JmaBulletin bulletin) {
        NotificationSource source = bulletin.source();
        notificationDispatcher.deliverBulletin(source, () -> {
            Settings current = settings;
            boolean enabled = bulletin.isTest() || current.policy.bulletinEnabled(source);
            BulletinChannels channels = current.bulletinChannels.get(source);
            return NotificationIntentFactory.fromBulletin(bulletin, current.profiles.get(source),
                    enabled && current.broadcast && channels.broadcast, enabled && current.title && channels.title,
                    enabled && current.alert && channels.sound);
        });
    }

    synchronized void handleWebSocketMessage(String message) {
        Settings current = settings;
        WolfxMessageProcessor.ProcessingResult result = processor.process(message, current.policy);
        if (result.outcome() == WolfxMessageProcessor.Outcome.JMA_BULLETINS) {
            result.bulletins().forEach(this::deliverBulletin);
        } else if (result.outcome() == WolfxMessageProcessor.Outcome.FRESH_REALTIME) {
            RealtimeEewEvent event = result.realtimeEvent();
            NotificationSource source = event.notificationSource();
            feedCountdown(event);
            notificationDispatcher.deliver(NotificationIntentFactory.fromRealtime(
                    event, current.timeFormat, current.broadcast, current.title, current.alert,
                    current.profiles.get(source)));
        } else if (result.outcome() == WolfxMessageProcessor.Outcome.CACHE_CHANGED) {
            WolfxMessageProcessor.EarthquakeListPresentation list = result.earthquakeList();
            boolean jma = list.source() == NotificationSource.JMA_EARTHQUAKE_LIST;
            if (jma ? current.jmaList : current.cencList) {
                notificationDispatcher.deliver(NotificationIntentFactory.earthquakeList(
                        list, current.listBroadcast, jma ? current.jmaTemplate : current.cencTemplate));
            }
        }
    }

    synchronized void eewTest(EewExample example) {
        Settings current = settings;
        notificationDispatcher.deliver(example.notice(current.timeFormat, current.profiles.get(example.source()),
                current.broadcast, current.title, current.alert));
        notificationDispatcher.deliverTestWarning(current.language.text("test.warning"));
        feedCountdownTest(example);
    }

    /**
     * /eew test <source>：沿用旧逻辑，用示例的原始发震时间触发倒计时。
     * 示例是历史地震，ETA 为负会走「盲区」立即提示已到达；要看到真实倒计时请用 yibin77 / region。
     */
    private void feedCountdownTest(EewExample example) {
        CountdownManager manager = countdown;
        if (manager == null) return;
        String source = countdownSource(example.source());
        if (source == null) return;
        manager.onEew(source,
                CountdownManager.parseDoubleSafe(example.latitude(), Double.NaN),
                CountdownManager.parseDoubleSafe(example.longitude(), Double.NaN),
                CountdownManager.parseDepthKm(example.depth()),
                CountdownManager.parseDoubleSafe(example.magnitude(), Double.NaN),
                CountdownManager.parseDoubleSafe(example.intensity(), -1.0),
                example.origin(), example.originPattern(), example.originZone(), example.region(), null);
    }

    /** /eew test yibin77：宜宾 M7.7 模拟（发震时间 = 当前 - 5 秒，保证倒计时为正）。 */
    synchronized void eewTestYibin77() {
        deliverRegionalTest("四川宜宾市", 28.77, 104.62, 7.7, null);
    }

    /** /eew test region：在指定坐标模拟 CENC 地震；target 非空时只给该玩家发倒计时（不广播通知）。 */
    synchronized void eewTestRegion(double lat, double lon, double magnitude, String region,
                                    org.bukkit.entity.Player target) {
        deliverRegionalTest(region, lat, lon, magnitude, target);
    }

    private void deliverRegionalTest(String region, double lat, double lon, double magnitude,
                                     org.bukkit.entity.Player target) {
        String originTimeStr = java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai"))
                .minusSeconds(5)
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        String depth = "10km";
        String intensity = "8";

        // 旧逻辑：指定了目标玩家就跳过全局广播/标题/声音，只给该玩家倒计时
        if (target == null) {
            Settings current = settings;
            if (current != null) {
                NotificationSource source = NotificationSource.CENC_EEW;
                notificationDispatcher.deliver(EewExample.regionalTest(
                        region, String.valueOf(lat), String.valueOf(lon), String.valueOf(magnitude),
                        depth, intensity, originTimeStr, current.timeFormat,
                        current.profiles.get(source), current.broadcast, current.title, current.alert));
            }
        }

        CountdownManager manager = countdown;
        if (manager != null) {
            manager.onTestEew("CENC", lat, lon, CountdownManager.parseDepthKm(depth), magnitude,
                    CountdownManager.parseDoubleSafe(intensity, -1.0), region, target);
        }
    }

    CountdownManager countdown() {
        return countdown;
    }
    String earthquakeInfo(boolean cenc) {
        Settings current = settings;
        EarthquakeInfoCache.Snapshot value = cenc ? earthquakeInfoCache.getCenc() : earthquakeInfoCache.getJma();
        return value == null ? current.language.text("info.empty")
                : value.format(cenc ? current.cencTemplate : current.jmaTemplate, current.timeFormat);
    }

    /** NotificationSource → 倒计时模块使用的 source 名；不支持的来源返回 null。 */
    private static String countdownSource(NotificationSource source) {
        switch (source) {
            case JMA_ALERT:
            case JMA_FORECAST:
                return "JMA";
            case SICHUAN_EEW:
                return "SICHUAN";
            case FUJIAN_EEW:
                return "FUJIAN";
            case CWA_EEW:
                return "CWA";
            case CENC_EEW:
                return "CENC";
            case CHONGQING_EEW:
                return "CHONGQING";
            default:
                return null;
        }
    }
    /** 把实时 EEW 转成倒计时模块需要的数值；取消报只触发 onCancel。 */
    private void feedCountdown(RealtimeEewEvent event) {
        CountdownManager manager = countdown;
        if (manager == null) return;

        String source = countdownSource(event.notificationSource());
        if (source == null) return;
        if (event.isCancelled()) {
            manager.onCancel();
            return;
        }

        String depth = "";
        String intensity = "";
        if (event instanceof JmaEewEvent) {
            JmaEewEvent jma = (JmaEewEvent) event;
            depth = jma.getDepth();
            intensity = jma.getMaximumIntensity();
        } else if (event instanceof RegionalEewEvent) {
            RegionalEewEvent regional = (RegionalEewEvent) event;
            depth = regional.getDepth();
            intensity = regional.getMaximumIntensity();
        }
        double lat = CountdownManager.parseDoubleSafe(event.getLatitude(), Double.NaN);
        double lon = CountdownManager.parseDoubleSafe(event.getLongitude(), Double.NaN);
        if (Double.isNaN(lat) || Double.isNaN(lon)) return;

        boolean japan = "JMA".equals(source);
        manager.onEew(source, lat, lon, CountdownManager.parseDepthKm(depth),
                CountdownManager.parseDoubleSafe(event.getMagnitude(), Double.NaN),
                CountdownManager.parseDoubleSafe(intensity, -1.0),
                event.getOriginTime(),
                japan ? "yyyy/MM/dd HH:mm:ss" : "yyyy-MM-dd HH:mm:ss",
                japan ? "Asia/Tokyo" : "Asia/Shanghai",
                event.getRegion(), null);
    }
    EarthquakeInfoCache earthquakeInfoCache() {
        return earthquakeInfoCache;
    }
}
