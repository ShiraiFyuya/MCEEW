package jp.wolfx.mceew.velocity;

/** Velocity 端 IP 定位配置：由代理统一请求腾讯地图，再经插件消息发给子服。 */
final class VelocityLocationConfig {
    private final boolean enabled;
    private final String provider;
    private final String key;
    private final String sk;
    private final double cacheHours;

    VelocityLocationConfig(boolean enabled, String provider, String key, String sk, double cacheHours) {
        this.enabled = enabled;
        this.provider = provider == null ? "" : provider.trim();
        this.key = key == null ? "" : key.trim();
        this.sk = sk == null ? "" : sk.trim();
        this.cacheHours = cacheHours;
    }

    static VelocityLocationConfig disabled() {
        return new VelocityLocationConfig(false, "tencent", "", "", 24.0);
    }

    boolean enabled() {
        return enabled;
    }

    String provider() {
        return provider;
    }

    String key() {
        return key;
    }

    String sk() {
        return sk;
    }

    double cacheHours() {
        return cacheHours;
    }

    /** 真正可用的条件：启用 + 支持的 provider + 填了 key。 */
    boolean usable() {
        return enabled && "tencent".equalsIgnoreCase(provider) && !key.isEmpty();
    }
}
