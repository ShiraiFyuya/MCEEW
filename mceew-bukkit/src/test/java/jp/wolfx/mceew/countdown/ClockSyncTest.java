package jp.wolfx.mceew.countdown;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** ClockSync 的纯计算部分：Date 头偏移估算与中位数。 */
class ClockSyncTest {

    @Test
    void offsetUsesTheRequestMidpointToCancelHalfTheLatency() {
        // 请求 1000ms 发出、1400ms 收到（单程 200ms），Date 头 = 5000ms
        // 服务器时间对应客户端 1200ms，偏移应为 3800ms
        assertEquals(3800, ClockSync.offsetFrom(5000, 1000, 1400));

        // 无延迟时偏移就是两者之差
        assertEquals(-250, ClockSync.offsetFrom(750, 1000, 1000));
    }

    @Test
    void medianPicksTheMiddleSampleAndIgnoresOutliers() {
        assertEquals(20, ClockSync.median(new long[]{40, 20, 10}));
        // 偶数个取中间两个的平均：(20 + 30) / 2
        assertEquals(25, ClockSync.median(new long[]{10, 50, 30, 20}));
        assertEquals(7, ClockSync.median(new long[]{7}));
        assertEquals(0, ClockSync.median(new long[0]));
        assertEquals(0, ClockSync.median(null));
    }

    @Test
    void medianIsStableForRepeatedValues() {
        assertEquals(-500, ClockSync.median(new long[]{-500, -500, -500}));
        assertEquals(0, ClockSync.median(new long[]{-100, 100}));
    }
}
