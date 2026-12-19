package jp.wolfx.mceew.countdown;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 倒计时用到的纯计算：全部无状态、无 Bukkit 依赖，便于单元测试。
 *
 * <p>物理口径与 {@link CountdownManager} 保持一致：
 * 走时用震源距 {@code sqrt(水平距离² + 深度²)}，烈度用水平距离。</p>
 */
public final class CountdownMath {

    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double DEFAULT_DEPTH_KM = 10.0;
    private static final double DEFAULT_SPEED_KM_PER_S = 3.5;

    private CountdownMath() {
    }

    /** 两点间大圆距离（km）。 */
    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(a));
    }

    /**
     * 按震源距查 S 波速度（km/s）。表格式 {@code {上界km, 速度}}，升序。
     * 超出最后一档时沿用最后一档速度。
     */
    public static double speedFor(double focalKm, double[][] speedTable) {
        if (speedTable == null || speedTable.length == 0) return DEFAULT_SPEED_KM_PER_S;
        for (double[] entry : speedTable) {
            if (focalKm <= entry[0]) return entry[1];
        }
        return speedTable[speedTable.length - 1][1];
    }

    /** S 波走时（秒）。 */
    public static double travelSeconds(double focalKm, double[][] speedTable) {
        return focalKm / speedFor(focalKm, speedTable);
    }

    /**
     * 预估烈度：{@code I = a + b*M + c*ln(水平距离 + d)}，结果裁剪到 0~12。
     * 系数默认取自小米手机地震预警（a=2.941, b=1.363, c=-1.494, d=7）。
     */
    public static double feltIntensity(double magnitude, double horizontalKm,
                                       double a, double b, double c, double d) {
        double value = a + b * magnitude + c * Math.log(horizontalKm + d);
        if (value < 0) return 0;
        if (value > 12) return 12;
        return value;
    }

    /** 解析 {@code yyyy/MM/dd HH:mm:ss} 这类本地时间，按指定时区转 epoch 毫秒。 */
    public static long parseTime(String text, String pattern, String zone) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(pattern);
        LocalDateTime local = LocalDateTime.parse(text, formatter);
        return local.atZone(ZoneId.of(zone)).toInstant().toEpochMilli();
    }

    /** {@code "10km"} / {@code "10"} / 未知 → km，未知默认 10 km 地壳深度。 */
    public static double parseDepthKm(String raw) {
        if (raw == null) return DEFAULT_DEPTH_KM;
        String cleaned = raw.replaceAll("[^0-9.\\-]", "");
        if (cleaned.isEmpty()) return DEFAULT_DEPTH_KM;
        try {
            return Double.parseDouble(cleaned);
        } catch (NumberFormatException e) {
            return DEFAULT_DEPTH_KM;
        }
    }

    /** 宽松解析：取数字部分，失败返回 {@code fallback}。 */
    public static double parseDoubleSafe(String raw, double fallback) {
        if (raw == null) return fallback;
        String cleaned = raw.replaceAll("[^0-9.\\-]", "");
        if (cleaned.isEmpty()) return fallback;
        try {
            return Double.parseDouble(cleaned);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /**
     * 报数后的间隔音：无感/微有感（<3）不插滴（non）；有感（3~<4）一声（di）；
     * 有感以上（>=4）两声（didi）。
     */
    public static String gapSound(double feltIntensity) {
        if (feltIntensity >= 4.0) return "didi";
        if (feltIntensity >= 3.0) return "di";
        return "non";
    }
    /** 逐秒报数用的音效事件名：1~9 → one..nine，其余（含 0 与 10+）→ ten。 */
    public static String digitKey(int n) {
        switch (n) {
            case 1: return "one";
            case 2: return "two";
            case 3: return "three";
            case 4: return "four";
            case 5: return "five";
            case 6: return "six";
            case 7: return "seven";
            case 8: return "eight";
            case 9: return "nine";
            default: return "ten";
        }
    }
}
