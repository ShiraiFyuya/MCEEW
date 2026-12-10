package jp.wolfx.mceew.countdown;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Logger;

import jp.wolfx.mceew.scheduler.PlatformScheduler;

/**
 * 服务器时钟校正。
 *
 * <p>倒计时依赖 {@code originEpoch + 走时 - now}，服务器时钟漂几秒，玩家看到的
 * "还有 N 秒" 就整体偏几秒。这里用 HTTP 响应的 {@code Date} 头做粗校正：
 * 取 {@code Date} 与请求往返中点的差值，多次采样取中位数，把偏移量叠加到当前时间上。</p>
 *
 * <p>精度受 {@code Date} 头 1 秒粒度限制，通常在 ±0.5 秒内，对倒计时足够。
 * 不做 NTP：UDP 123 在很多机房被封，HTTP 通道更可靠。</p>
 */
public final class ClockSync {

    private static final long MAX_OFFSET_MS = TimeUnit.HOURS.toMillis(12);
    private static final int SAMPLES_PER_URL = 3;
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final long MAX_RTT_MS = 2000;

    private final HttpClient client;
    private final Logger logger;
    private final List<String> urls;

    private volatile long offsetMs;
    private volatile boolean synced;
    private volatile String lastSource = "";
    private volatile long lastSyncAt;
    private volatile boolean running;

    public ClockSync(HttpClient client, Logger logger, List<String> urls) {
        this.client = client;
        this.logger = logger;
        this.urls = urls == null ? List.of() : List.copyOf(urls);
    }

    /** 校正后的当前时间；尚未同步时等价于本地时间。 */
    public long now() {
        return System.currentTimeMillis() + offsetMs;
    }

    public long offsetMs() {
        return offsetMs;
    }

    public boolean synced() {
        return synced;
    }

    public String describe() {
        if (!synced) return "clock-sync: unsynced";
        return "clock-sync: offset=" + offsetMs + "ms source=" + lastSource
                + " age=" + ((System.currentTimeMillis() - lastSyncAt) / 1000) + "s";
    }

    /** 首次同步 + 按间隔重复。重复同步失败时保留上一次的偏移量。 */
    public void start(PlatformScheduler scheduler, long intervalHours) {
        if (running) return;
        running = true;
        syncNow(scheduler, ok -> {
            if (!ok) logger.warning("Clock sync failed; countdown keeps using local time.");
        });
        long interval = Math.max(1, intervalHours);
        scheduleNext(scheduler, interval);
    }

    private void scheduleNext(PlatformScheduler scheduler, long intervalHours) {
        if (!running) return;
        scheduler.runAsyncDelayed(() -> {
            syncNow(scheduler, ok -> {
                if (!ok) logger.fine("Clock sync failed; keeping previous offset " + offsetMs + "ms.");
            });
            scheduleNext(scheduler, intervalHours);
        }, intervalHours, TimeUnit.HOURS);
    }

    public void stop() {
        running = false;
    }

    /** 异步采样；完成后回到 {@code done}（可能在异步线程）。 */
    public void syncNow(PlatformScheduler scheduler, Consumer<Boolean> done) {
        if (urls.isEmpty()) {
            done.accept(false);
            return;
        }
        scheduler.runAsync(() -> {
            List<Long> offsets = new ArrayList<>();
            String source = "";
            for (String url : urls) {
                Long offset = sample(url);
                if (offset != null) {
                    offsets.add(offset);
                    source = url;
                    if (offsets.size() >= SAMPLES_PER_URL) break;
                }
            }
            if (offsets.isEmpty()) {
                done.accept(false);
                return;
            }
            long median = median(offsets.stream().mapToLong(Long::longValue).toArray());
            long clamped = Math.max(-MAX_OFFSET_MS, Math.min(MAX_OFFSET_MS, median));
            offsetMs = clamped;
            synced = true;
            lastSource = source;
            lastSyncAt = System.currentTimeMillis();
            if (Math.abs(clamped) >= 1000) {
                logger.warning("Server clock differs from network time by " + clamped
                        + "ms; countdown uses corrected time (" + source + ").");
            } else {
                logger.info("Clock sync: offset=" + clamped + "ms (" + source + ").");
            }
            done.accept(true);
        });
    }

    /** 单个 URL 采样一次；失败返回 null。 */
    private Long sample(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(TIMEOUT)
                    .method("HEAD", HttpRequest.BodyPublishers.noBody())
                    .build();
            long startMs = System.currentTimeMillis();
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            long endMs = System.currentTimeMillis();
            Optional<String> header = response.headers().firstValue("date");
            if (header.isEmpty()) return null;
            // 往返太久的样本误差大（Date 头本身只到秒），直接丢弃
            if (endMs - startMs > MAX_RTT_MS) return null;
            long serverMs = ZonedDateTime.parse(header.get(), DateTimeFormatter.RFC_1123_DATE_TIME)
                    .toInstant().toEpochMilli();
            return offsetFrom(serverMs, startMs, endMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    // --- 纯计算（可单测） ---

    /** {@code Date} 头只到秒，用请求往返中点抵消一半的传输延迟。 */
    public static long offsetFrom(long serverMs, long requestStartMs, long requestEndMs) {
        long midMs = requestStartMs + (requestEndMs - requestStartMs) / 2;
        return serverMs - midMs;
    }

    /** 中位数；偶数个取中间两个的平均。空数组返回 0。 */
    public static long median(long[] values) {
        if (values == null || values.length == 0) return 0;
        long[] sorted = values.clone();
        Arrays.sort(sorted);
        int middle = sorted.length / 2;
        if (sorted.length % 2 == 1) return sorted[middle];
        return sorted[middle - 1] + (sorted[middle] - sorted[middle - 1]) / 2;
    }
}
