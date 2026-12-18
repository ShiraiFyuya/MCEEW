package jp.wolfx.mceew.velocity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Velocity 端 location 段（代理统一下发 IP 定位）的配置解析。 */
class VelocityLocationConfigTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void missingConfigDefaultsToDisabled() throws Exception {
        Path directory = temporaryDirectory.resolve("mceew");
        VelocityConfigSnapshot snapshot = new VelocityConfigLoader(directory).load();

        VelocityLocationConfig location = snapshot.locationConfig();
        assertFalse(location.enabled());
        assertFalse(location.usable());
        assertTrue(Files.readString(directory.resolve("config.yml")).contains("location:"));
    }

    @Test
    void parsesConfiguredValues() throws Exception {
        Path directory = temporaryDirectory.resolve("mceew");
        VelocityConfigLoader loader = new VelocityConfigLoader(directory);
        loader.load();

        Path config = directory.resolve("config.yml");
        String original = Files.readString(config);
        String replaced = original.replace(
                "location:\n  enable: false\n  provider: tencent\n  key: \"\"\n  sk: \"\"\n  cache-hours: 24",
                "location:\n  enable: true\n  provider: tencent\n  key: \"KEY123\"\n  sk: \"SECRET\"\n  cache-hours: 12");
        assertFalse(original.equals(replaced), "bundled config 里应能找到 location 默认块");
        Files.writeString(config, replaced, StandardCharsets.UTF_8);

        VelocityLocationConfig location = loader.load().locationConfig();
        assertTrue(location.enabled());
        assertTrue(location.usable());
        assertEquals("tencent", location.provider());
        assertEquals("KEY123", location.key());
        assertEquals("SECRET", location.sk());
        assertEquals(12.0, location.cacheHours(), 1e-9);
    }

    @Test
    void rejectsInvalidCacheHours() throws Exception {
        Path directory = temporaryDirectory.resolve("mceew");
        VelocityConfigLoader loader = new VelocityConfigLoader(directory);
        loader.load();

        Path config = directory.resolve("config.yml");
        String replaced = Files.readString(config).replace("  cache-hours: 24\n", "  cache-hours: -5\n");
        Files.writeString(config, replaced, StandardCharsets.UTF_8);

        assertThrows(VelocityConfigException.class, loader::load);
    }
}
