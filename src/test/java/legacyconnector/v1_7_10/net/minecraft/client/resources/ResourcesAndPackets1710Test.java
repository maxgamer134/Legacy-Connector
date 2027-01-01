package legacyconnector.v1_7_10.net.minecraft.client.resources;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationMetadataSection;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSection;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSectionSerializer;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSerializer;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C0BPacketEntityAction;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C12PacketUpdateSign;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's own .mcmeta sections, the sprite lists of an atlas, and two packets a mod reads back. */
class ResourcesAndPackets1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Own implements IMetadataSection {
    }

    private static final class Reader implements IMetadataSectionSerializer {
        private final Own made = new Own();

        @Override
        public String getSectionName() {
            return "ownsection";
        }

        @Override
        public Object deserialize(JsonElement json, Type type, JsonDeserializationContext context) {
            return made;
        }
    }

    @Test
    void aRegisteredSectionIsReadByItsSerializer() {
        var serializer = new IMetadataSerializer();
        var reader = new Reader();
        serializer.registerMetadataSectionType(reader, Own.class);
        var json = JsonParser.parseString("{\"ownsection\":{}}").getAsJsonObject();
        assertSame(reader.made, serializer.parseMetadataSection("ownsection", json));
        assertNull(serializer.parseMetadataSection("animation", json));
    }

    /** SimpleResource reads with the serializer it was given. */
    @Test
    void aResourceReadsItsSectionsWithItsSerializer() {
        var serializer = new IMetadataSerializer();
        var reader = new Reader();
        serializer.registerMetadataSectionType(reader, Own.class);
        var meta = new ByteArrayInputStream("{\"ownsection\":{}}".getBytes(StandardCharsets.UTF_8));
        var resource = new SimpleResource(new ResourceLocation("a:b"), null, meta, serializer);
        assertSame(reader.made, resource.getMetadata("ownsection"));
    }

    @Test
    void theAtlasListsItsSpritesAndTheAnimatedOnesApart() throws Exception {
        var atlas = new TextureMap(0, "textures/blocks");
        atlas.registerIcon("listtest_still");
        var moving = (TextureAtlasSprite) atlas.registerIcon("listtest_moving");
        moving.mcc$setAnimation(new AnimationMetadataSection(List.of(), 16, 16, 1));
        var field = TextureMap.class.getDeclaredField("mapUploadedSprites");
        field.setAccessible(true);
        var all = (Map<?, ?>) field.get(atlas);
        assertNotNull(all.get("listtest_still"));
        assertSame(moving, all.get("listtest_moving"));
        assertEquals(List.of(moving), TextureMap.mcc$get$listAnimatedSprites(atlas));
    }

    @Test
    void anEntityActionKeepsItsNumberAndStrength() {
        var jump = new C0BPacketEntityAction(null, 6, 80);
        assertEquals(6, jump.func_149513_d());
        assertEquals(80, jump.func_149512_e());
        assertEquals(ServerboundPlayerCommandPacket.Action.START_RIDING_JUMP, jump.mcc$modernAction());
    }

    /** The old constructor copied the four lines. */
    @Test
    void aSignPacketKeepsItsPlaceAndACopyOfItsLines() {
        String[] lines = {"a", "b", "c", "d"};
        var packet = new C12PacketUpdateSign(1, 2, 3, lines);
        assertEquals(1, packet.getX());
        assertEquals(2, packet.getY());
        assertEquals(3, packet.getZ());
        assertNotSame(lines, packet.getLines());
        assertArrayEquals(lines, packet.getLines());
    }
}
