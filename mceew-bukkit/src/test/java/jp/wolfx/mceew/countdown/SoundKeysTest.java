package jp.wolfx.mceew.countdown;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 音效命名空间解析与展开：CE 资源包（yujing）与普通资源包（minecraft）通用。 */
class SoundKeysTest {

    @Test
    void emptyConfigFallsBackToBothBuiltInNamespaces() {
        assertEquals(Arrays.asList("yujing", "minecraft"), SoundKeys.parseNamespaces(null));
        assertEquals(Arrays.asList("yujing", "minecraft"), SoundKeys.parseNamespaces(""));
        assertEquals(Arrays.asList("yujing", "minecraft"), SoundKeys.parseNamespaces(Collections.emptyList()));
    }

    @Test
    void legacySingleStringStillProducesBothNamespaces() {
        // 旧配置 namespace: "yujing"（字符串）升级后也能兼容普通资源包
        assertEquals(Arrays.asList("yujing", "minecraft"), SoundKeys.parseNamespaces("yujing"));
        // 配置为 minecraft 时排第一，仍补上 yujing
        assertEquals(Arrays.asList("minecraft", "yujing"), SoundKeys.parseNamespaces("minecraft"));
    }

    @Test
    void listConfigKeepsOrderAndAppendsBuiltIns() {
        assertEquals(Arrays.asList("foo", "bar", "yujing", "minecraft"),
                SoundKeys.parseNamespaces(Arrays.asList(" foo: ", "bar", null, "")));
        // 逗号分隔的字符串同样支持
        assertEquals(Arrays.asList("foo", "bar", "yujing", "minecraft"),
                SoundKeys.parseNamespaces("foo, bar"));
    }

    @Test
    void expandTriesConfiguredNamespacesAndBothBuiltIns() {
        List<String> keys = SoundKeys.expand("yujing:one", SoundKeys.DEFAULT_NAMESPACES);
        assertEquals(Arrays.asList("yujing:one", "minecraft:one"), keys);

        List<String> tag = SoundKeys.expand("yujing:tag2", Arrays.asList("custom"));
        assertEquals(Arrays.asList("yujing:tag2", "custom:tag2", "minecraft:tag2"), tag);
    }

    @Test
    void expandKeepsBareOrInvalidKeysAsIs() {
        assertEquals(Collections.singletonList("one"), SoundKeys.expand("one", SoundKeys.DEFAULT_NAMESPACES));
        assertEquals(Collections.emptyList(), SoundKeys.expand(null, SoundKeys.DEFAULT_NAMESPACES));
        assertEquals(Collections.emptyList(), SoundKeys.expand("   ", SoundKeys.DEFAULT_NAMESPACES));
    }

    @Test
    void expandDoesNotDuplicateTheSameNamespace() {
        List<String> keys = SoundKeys.expand("minecraft:di", Arrays.asList("minecraft", "yujing"));
        assertEquals(Arrays.asList("minecraft:di", "yujing:di"), keys);
        assertTrue(keys.contains("minecraft:di"));
        assertFalse(keys.contains("yujing:yujing:di"));
    }
}
