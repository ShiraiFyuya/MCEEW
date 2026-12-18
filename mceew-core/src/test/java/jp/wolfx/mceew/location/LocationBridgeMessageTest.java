package jp.wolfx.mceew.location;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 代理→子服插件消息载荷的编解码。 */
class LocationBridgeMessageTest {

    @Test
    void roundTripsThroughJsonBytes() {
        LocationBridgeMessage message = new LocationBridgeMessage(
                "117.189.5.195", 26.6476, 106.6302, "贵州省", "贵阳市", "南明区", 1700000000000L);

        byte[] payload = message.encode();
        LocationBridgeMessage decoded = LocationBridgeMessage.decode(payload);

        assertNotNull(decoded);
        assertEquals(message.ip, decoded.ip);
        assertEquals(message.lat, decoded.lat, 1e-9);
        assertEquals(message.lon, decoded.lon, 1e-9);
        assertEquals(message.province, decoded.province);
        assertEquals(message.city, decoded.city);
        assertEquals(message.district, decoded.district);
        assertEquals(message.fetchedMs, decoded.fetchedMs);

        OnlineLocationProvider.Result result = decoded.toResult();
        assertEquals(message.lat, result.lat, 1e-9);
        assertEquals(message.city, result.city);
    }

    @Test
    void optionalFieldsMayBeAbsent() {
        LocationBridgeMessage decoded = LocationBridgeMessage.decode(
                "{\"ip\":\"1.2.3.4\",\"lat\":30.5,\"lng\":104.1}");
        assertNotNull(decoded);
        assertEquals("1.2.3.4", decoded.ip);
        assertEquals(30.5, decoded.lat, 1e-9);
        assertNull(decoded.city);
        assertTrue(decoded.fetchedMs > 0, "缺少时间戳时应补成当前时间");
    }

    @Test
    void rejectsMalformedOrIncompletePayloads() {
        assertNull(LocationBridgeMessage.decode((byte[]) null));
        assertNull(LocationBridgeMessage.decode(new byte[0]));
        assertNull(LocationBridgeMessage.decode("not json".getBytes(StandardCharsets.UTF_8)));
        assertNull(LocationBridgeMessage.decode("{\"lat\":1,\"lng\":2}"));
        assertNull(LocationBridgeMessage.decode("{\"ip\":\"\",\"lat\":1,\"lng\":2}"));
        assertNull(LocationBridgeMessage.decode("{\"ip\":\"1.2.3.4\",\"lng\":2}"));
    }

    @Test
    void channelNameMatchesVelocityNamespace() {
        assertEquals("mceew:location", LocationBridgeMessage.CHANNEL);
    }

    @Test
    void payloadSnakeCaseFieldNames() {
        LocationBridgeMessage message = new LocationBridgeMessage("1.2.3.4", 1, 2, null, null, null, 5L);
        JsonObject json = JsonParser.parseString(new String(message.encode(), StandardCharsets.UTF_8)).getAsJsonObject();
        assertTrue(json.has("lat"));
        assertTrue(json.has("lng"));
        assertEquals(5L, json.get("fetched").getAsLong());
    }
}
