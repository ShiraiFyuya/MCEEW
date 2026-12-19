package jp.wolfx.mceew.countdown;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.format.DateTimeParseException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CountdownMath 的纯计算测试：走时、烈度、时间解析、数值兜底。 */
class CountdownMathTest {

    private static final double[][] SPEEDS = {
            {50, 3.6},
            {100, 3.8},
            {300, 4.0},
            {10000, 4.5}
    };

    @Test
    void haversineMatchesKnownCityDistances() {
        // 成都(30.67,104.06) → 重庆(29.56,106.55) 实际直线距离约 300 km
        double chengduChongqing = CountdownMath.haversineKm(30.67, 104.06, 29.56, 106.55);
        assertTrue(chengduChongqing > 260 && chengduChongqing < 340,
                "成都-重庆应在 260~340km，实际 " + chengduChongqing);

        // 同一点距离为 0
        assertEquals(0.0, CountdownMath.haversineKm(30.0, 104.0, 30.0, 104.0), 1e-9);

        // 赤道上 1 度经度 ≈ 111.19 km
        assertEquals(111.19, CountdownMath.haversineKm(0, 0, 0, 1), 0.5);
    }

    @Test
    void speedTableUsesTheFirstTierThatCoversTheDistance() {
        assertEquals(3.6, CountdownMath.speedFor(0, SPEEDS), 1e-9);
        assertEquals(3.6, CountdownMath.speedFor(50, SPEEDS), 1e-9);
        assertEquals(3.8, CountdownMath.speedFor(50.1, SPEEDS), 1e-9);
        assertEquals(4.0, CountdownMath.speedFor(250, SPEEDS), 1e-9);
        assertEquals(4.5, CountdownMath.speedFor(99999, SPEEDS), 1e-9);
    }

    @Test
    void speedFallsBackWhenTableIsEmpty() {
        assertEquals(3.5, CountdownMath.speedFor(120, new double[0][]), 1e-9);
        assertEquals(3.5, CountdownMath.speedFor(120, null), 1e-9);
    }

    @Test
    void travelSecondsDividesByTheTierSpeed() {
        // 400 km 落在 300~10000 档 → 4.5 km/s
        assertEquals(400 / 4.5, CountdownMath.travelSeconds(400, SPEEDS), 1e-6);
        // 50 km 落在第一档 → 3.6 km/s
        assertEquals(50 / 3.6, CountdownMath.travelSeconds(50, SPEEDS), 1e-6);
    }

    @Test
    void feltIntensityFollowsTheXiaomiFormula() {
        // M7 震中 10 km：2.941 + 1.363*7 - 1.494*ln(17) ≈ 8.2
        double nearStrong = CountdownMath.feltIntensity(7.0, 10, 2.941, 1.363, -1.494, 7);
        assertTrue(nearStrong > 7.5 && nearStrong < 9.0, "M7@10km 应在 7.5~9，实际 " + nearStrong);

        // M4 距离 100 km：约 1.4（有感但不强）
        double moderate = CountdownMath.feltIntensity(4.0, 100, 2.941, 1.363, -1.494, 7);
        assertTrue(moderate > 1.0 && moderate < 1.8, "M4@100km 应在 1.0~1.8，实际 " + moderate);
    }

    @Test
    void feltIntensityIsClampedIntoZeroToTwelve() {
        assertEquals(0.0, CountdownMath.feltIntensity(1.0, 5000, 2.941, 1.363, -1.494, 7), 1e-9);
        assertEquals(12.0, CountdownMath.feltIntensity(9.9, 0.001, 2.941, 1.363, -1.494, 7), 1e-9);
    }

    @Test
    void parseTimeRespectsTheSourceTimeZone() {
        long japan = CountdownMath.parseTime("2024/01/01 16:10:08", "yyyy/MM/dd HH:mm:ss", "Asia/Tokyo");
        assertEquals(Instant.parse("2024-01-01T07:10:08Z").toEpochMilli(), japan);

        long china = CountdownMath.parseTime("2024-01-01 16:10:08", "yyyy-MM-dd HH:mm:ss", "Asia/Shanghai");
        assertEquals(Instant.parse("2024-01-01T08:10:08Z").toEpochMilli(), china);

        // 东八区比东九区晚一小时发震时，同一本地时间对应的 epoch 相差 1 小时
        assertEquals(3600_000L, china - japan);
    }

    @Test
    void parseTimeRejectsMalformedInput() {
        assertThrows(DateTimeParseException.class,
                () -> CountdownMath.parseTime("2024-01-01", "yyyy/MM/dd HH:mm:ss", "Asia/Tokyo"));
    }

    @Test
    void depthParsingStripsUnitsAndDefaultsToTenKilometres() {
        assertEquals(10.0, CountdownMath.parseDepthKm("10km"), 1e-9);
        assertEquals(10.0, CountdownMath.parseDepthKm("10"), 1e-9);
        assertEquals(35.5, CountdownMath.parseDepthKm("35.5km"), 1e-9);
        assertEquals(10.0, CountdownMath.parseDepthKm("?"), 1e-9);
        assertEquals(10.0, CountdownMath.parseDepthKm("不明"), 1e-9);
        assertEquals(10.0, CountdownMath.parseDepthKm(null), 1e-9);
    }

    @Test
    void looseNumberParsingKeepsDigitsAndFallsBack() {
        assertEquals(7.4, CountdownMath.parseDoubleSafe("7.4", Double.NaN), 1e-9);
        assertEquals(7.4, CountdownMath.parseDoubleSafe("M7.4", Double.NaN), 1e-9);
        assertEquals(-1.0, CountdownMath.parseDoubleSafe("", -1.0), 1e-9);
        assertEquals(-1.0, CountdownMath.parseDoubleSafe(null, -1.0), 1e-9);
        assertEquals(-1.0, CountdownMath.parseDoubleSafe("不明", -1.0), 1e-9);
    }

    @Test
    void digitKeyCoversOneToTenAndBeyond() {
        assertEquals("one", CountdownMath.digitKey(1));
        assertEquals("nine", CountdownMath.digitKey(9));
        assertEquals("ten", CountdownMath.digitKey(10));
        assertEquals("ten", CountdownMath.digitKey(0));
        assertEquals("ten", CountdownMath.digitKey(99));
    }

    @Test
    void gapSoundFollowsFeltIntensityTiers() {
        assertEquals("non", CountdownMath.gapSound(0.5));
        assertEquals("non", CountdownMath.gapSound(2.99));
        assertEquals("di", CountdownMath.gapSound(3.0));
        assertEquals("di", CountdownMath.gapSound(3.99));
        assertEquals("didi", CountdownMath.gapSound(4.0));
        assertEquals("didi", CountdownMath.gapSound(7.5));
    }
}