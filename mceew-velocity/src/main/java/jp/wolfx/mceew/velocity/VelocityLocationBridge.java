package jp.wolfx.mceew.velocity;

import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import java.net.InetSocketAddress;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import jp.wolfx.mceew.location.LocationBridgeMessage;
import jp.wolfx.mceew.location.OnlineLocationProvider;
import org.slf4j.Logger;

/**
 * 代理端统一做腾讯地图 IP 定位，再通过插件消息 {@code mceew:location} 下发给玩家所在的后端子服。
 *
 * <p>子服设置 {@code Countdown.online-location.mode: proxy} 后不再自己请求腾讯 API，
 * 整个网络只由代理发一次请求；结果在代理端按 IP 缓存（默认 24 小时），
 * 玩家切换子服时直接把缓存重新发给新子服。</p>
 */
final class VelocityLocationBridge implements AutoCloseable {
    static final MinecraftChannelIdentifier CHANNEL =
            MinecraftChannelIdentifier.create("mceew", "location");

    private final Logger logger;
    private final VelocityJulLogger coreLogger;
    private final OnlineLocationProvider provider;
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();
    private final ExecutorService executor;
    private final AtomicBoolean closed = new AtomicBoolean();

    VelocityLocationBridge(Logger logger, VelocityLocationConfig config) {
        this.logger = logger;
        this.coreLogger = new VelocityJulLogger(logger);
        this.provider = new OnlineLocationProvider(
                config.provider(), config.key(), config.sk(), config.cacheHours(), coreLogger.logger());
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "mceew-location-bridge");
            thread.setDaemon(true);
            return thread;
        });
    }

    boolean isEnabled() {
        return provider.isEnabled();
    }

    /** 玩家连上（或切换）后端子服时调用：命中缓存直接发，否则异步查一次。 */
    void offer(Player player) {
        if (player == null || closed.get() || !provider.isEnabled()) return;
        InetSocketAddress address = player.getRemoteAddress();
        if (address == null || address.getAddress() == null) return;
        String ip = address.getAddress().getHostAddress();
        if (OnlineLocationProvider.isPrivateIp(ip)) return;

        OnlineLocationProvider.Result cached = provider.cached(ip);
        if (cached != null) {
            send(player, ip, cached);
            return;
        }
        if (!inFlight.add(ip)) return;
        try {
            executor.submit(() -> {
                try {
                    OnlineLocationProvider.Result result = provider.lookup(ip);
                    if (result != null) {
                        send(player, ip, result);
                    } else {
                        logger.debug("MCEEW location lookup failed for {}; backend keeps offline lookup", ip);
                    }
                } catch (RuntimeException error) {
                    logger.warn("MCEEW location lookup failed for {}", ip, error);
                } finally {
                    inFlight.remove(ip);
                }
            });
        } catch (RejectedExecutionException error) {
            inFlight.remove(ip);
        }
    }

    private void send(Player player, String ip, OnlineLocationProvider.Result result) {
        if (closed.get()) return;
        LocationBridgeMessage message = LocationBridgeMessage.from(ip, result);
        if (message == null) return;
        try {
            Optional<ServerConnection> server = player.getCurrentServer();
            if (!server.isPresent()) return;
            server.get().sendPluginMessage(CHANNEL, message.encode());
        } catch (RuntimeException error) {
            logger.warn("MCEEW location relay failed for {}", ip, error);
        }
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) return;
        executor.shutdownNow();
        coreLogger.close();
    }
}
