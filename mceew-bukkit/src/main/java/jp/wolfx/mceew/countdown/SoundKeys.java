package jp.wolfx.mceew.countdown;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 倒计时音效的命名空间处理。
 *
 * <p>同一批语音素材存在两种资源包：CraftEngine 包里注册在 {@code yujing}（{@code yujing:one}），
 * 普通原版资源包里注册在 {@code minecraft}（{@code minecraft:one}）。播放时对同一个事件名
 * 尝试所有候选命名空间，客户端只认自己装了的那个包，另一个未知事件会被忽略。</p>
 */
public final class SoundKeys {

    /** 始终兼容的两个内置命名空间：CE 包与普通资源包。 */
    public static final List<String> DEFAULT_NAMESPACES =
            Collections.unmodifiableList(Arrays.asList("yujing", "minecraft"));

    private SoundKeys() {
    }

    /**
     * 把配置里的 {@code Countdown.sound.namespace} 解析成候选命名空间列表。
     * 支持字符串（可用逗号分隔）或 YAML 列表；为空时使用内置默认值，并始终把
     * {@code yujing} / {@code minecraft} 补在末尾（去重）。
     */
    public static List<String> parseNamespaces(Object raw) {
        List<String> configured = new ArrayList<>();
        if (raw instanceof List) {
            for (Object item : (List<?>) raw) {
                if (item != null) configured.add(item.toString());
            }
        } else if (raw != null) {
            configured.addAll(Arrays.asList(raw.toString().split(",")));
        }

        LinkedHashSet<String> cleaned = new LinkedHashSet<>();
        for (String value : configured) {
            if (value == null) continue;
            String ns = value.trim();
            if (ns.endsWith(":")) ns = ns.substring(0, ns.length() - 1);
            if (!ns.isEmpty()) cleaned.add(ns);
        }
        cleaned.addAll(DEFAULT_NAMESPACES);
        return Collections.unmodifiableList(new ArrayList<>(cleaned));
    }

    /**
     * 把 {@code "命名空间:事件名"} 展开成要播放的候选 key：原 key 排最前，
     * 然后是配置的命名空间，最后补上内置的 {@code yujing} 与 {@code minecraft}。
     * 没有命名空间的裸事件名按原样返回。
     */
    public static List<String> expand(String key, List<String> namespaces) {
        if (key == null) return Collections.emptyList();
        String trimmed = key.trim();
        if (trimmed.isEmpty()) return Collections.emptyList();

        int idx = trimmed.indexOf(':');
        if (idx <= 0 || idx == trimmed.length() - 1) {
            return Collections.singletonList(trimmed);
        }
        String path = trimmed.substring(idx + 1);

        LinkedHashSet<String> keys = new LinkedHashSet<>();
        keys.add(trimmed);
        if (namespaces != null) {
            for (String ns : namespaces) {
                if (ns != null && !ns.trim().isEmpty()) keys.add(ns.trim() + ":" + path);
            }
        }
        for (String ns : DEFAULT_NAMESPACES) {
            keys.add(ns + ":" + path);
        }
        return Collections.unmodifiableList(new ArrayList<>(keys));
    }
}
