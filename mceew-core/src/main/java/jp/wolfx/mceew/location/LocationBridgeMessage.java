package jp.wolfx.mceew.location;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;

/**
 * 代理 → 子服的 IP 定位结果（插件消息 {@code mceew:location} 的载荷）。
 *
 * <p>Velocity 端只做一次腾讯地图请求，把结果发给玩家所在的后端子服；
 * 子服走 {@code Countdown.online-location.mode: proxy} 时直接用这份缓存，不再自己请求 API。</p>
 */
public final class LocationBridgeMessage {

    /** 插件消息频道名（Bukkit 侧 "mceew:location"，Velocity 侧 {@code MinecraftChannelIdentifier.create("mceew", "location")}）。 */
    public static final String CHANNEL = "mceew:location";

    public final String ip;
    public final double lat;
    public final double lon;
    public final String province;
    public final String city;
    public final String district;
    public final long fetchedMs;

    public LocationBridgeMessage(String ip, double lat, double lon,
                                 String province, String city, String district, long fetchedMs) {
        this.ip = ip;
        this.lat = lat;
        this.lon = lon;
        this.province = province;
        this.city = city;
        this.district = district;
        this.fetchedMs = fetchedMs;
    }

    public static LocationBridgeMessage from(String ip, OnlineLocationProvider.Result result) {
        if (ip == null || result == null) return null;
        return new LocationBridgeMessage(ip, result.lat, result.lon,
                result.province, result.city, result.district, result.fetchedMs);
    }

    /** 转成 {@link OnlineLocationProvider.Result}，可直接放进缓存。 */
    public OnlineLocationProvider.Result toResult() {
        return new OnlineLocationProvider.Result(lat, lon, province, city, district, fetchedMs);
    }

    public byte[] encode() {
        JsonObject root = new JsonObject();
        root.addProperty("ip", ip);
        root.addProperty("lat", lat);
        root.addProperty("lng", lon);
        if (province != null) root.addProperty("province", province);
        if (city != null) root.addProperty("city", city);
        if (district != null) root.addProperty("district", district);
        root.addProperty("fetched", fetchedMs);
        return root.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** 解析失败返回 null（子服忽略非法消息，不影响其它功能）。 */
    public static LocationBridgeMessage decode(byte[] data) {
        if (data == null || data.length == 0) return null;
        try {
            return decode(new String(data, StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static LocationBridgeMessage decode(String json) {
        if (json == null || json.isEmpty()) return null;
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) return null;
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("ip") || !root.has("lat") || !root.has("lng")) return null;
            String ip = root.get("ip").getAsString();
            if (ip == null || ip.isEmpty()) return null;
            double lat = root.get("lat").getAsDouble();
            double lon = root.get("lng").getAsDouble();
            if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
            String province = textOrNull(root, "province");
            String city = textOrNull(root, "city");
            String district = textOrNull(root, "district");
            long fetchedMs = root.has("fetched") ? root.get("fetched").getAsLong() : 0L;
            if (fetchedMs <= 0) {
                // 没带时间戳的旧消息按“现在”算，避免立刻过期
                fetchedMs = System.currentTimeMillis();
            }
            return new LocationBridgeMessage(ip, lat, lon, province, city, district, fetchedMs);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String textOrNull(JsonObject root, String member) {
        if (!root.has(member) || root.get(member).isJsonNull()) return null;
        String value = root.get(member).getAsString();
        return value == null || value.isEmpty() ? null : value;
    }
}
