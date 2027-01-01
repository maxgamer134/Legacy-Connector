package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableCommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import io.netty.buffer.Unpooled;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler;
import legacyconnector.v1_20_1.net.minecraftforge.fml.config.IConfigEvent;
import legacyconnector.v1_20_1.net.minecraftforge.fml.config.LegacyModConfig;
import legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel;
import net.minecraft.client.searchtree.SearchTree;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The G10 leftovers: raw payloads on owned and unowned channels, a config loaded by hand (Forge's preload pattern), the client search registry. */
class FacadeLeftovers1201Test {
    /** A spec with one int entry "value" (default 3) that remembers what it was given. */
    static final class OneValueSpec implements IConfigSpec {
        IConfigSpec.ILoadedConfig accepted;

        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public void validateSpec(ModConfig config) {
        }

        @Override
        public boolean isCorrect(UnmodifiableCommentedConfig config) {
            return config.get("value") instanceof Integer;
        }

        @Override
        public void correct(CommentedConfig config) {
            if (!(config.get("value") instanceof Integer)) config.set("value", 3);
        }

        @Override
        public void acceptConfig(IConfigSpec.ILoadedConfig config) {
            accepted = config;
        }
    }

    private static FriendlyByteBuf bytes(int... values) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        for (int v : values) b.writeByte(v);
        return b;
    }

    @Test
    void rawBytesOnAnEventChannelBecomeItsPayload() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("lctest", "event_raw");
        new EventNetworkChannel(id);
        CustomPacketPayload p = FacadeCompat.rawPayload(id, bytes(1, 2, 3));
        assertInstanceOf(EventNetworkChannel.Payload.class, p);
        assertEquals(id, FacadeCompat.payloadId(p));
        FriendlyByteBuf data = FacadeCompat.payloadData(p);
        assertEquals(3, data.readableBytes());
        assertEquals(1, data.readByte());
    }

    @Test
    void rawBytesOnAnUnownedChannelTravelInTheEnvelope() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("lctest", "nobody_owns_this");
        FriendlyByteBuf src = bytes(4, 5);
        CustomPacketPayload p = FacadeCompat.rawPayload(id, src);
        assertInstanceOf(LegacyRawPayload.class, p);
        assertSame(LegacyRawPayload.TYPE, p.type());
        assertEquals(id, FacadeCompat.payloadId(p));
        assertEquals(2, src.readableBytes()); // the mod's buffer is not consumed
        // the envelope codec round-trips id and bytes
        FriendlyByteBuf wire = new FriendlyByteBuf(Unpooled.buffer());
        LegacyRawPayload.CODEC.encode(wire, (LegacyRawPayload) p);
        LegacyRawPayload back = LegacyRawPayload.CODEC.decode(wire);
        assertEquals(id, back.id());
        assertArrayEquals(new byte[] {4, 5}, back.data());
    }

    @Test
    void readerCreatesAMissingFileWithDefaultsAndCorrectsABadOne(@TempDir Path dir) throws Exception {
        OneValueSpec spec = new OneValueSpec();
        LegacyModConfig cfg = new LegacyModConfig(ModConfig.Type.COMMON, spec, null, "lctest-pre.toml");
        CommentedFileConfig data = new ConfigFileTypeHandler().reader(dir).apply(cfg);
        assertEquals(3, (int) data.get("value"));
        data.close();
        assertTrue(Files.exists(dir.resolve("lctest-pre.toml")));

        Files.writeString(dir.resolve("bad.toml"), "value = \"text\"\n");
        CommentedFileConfig fixed = ConfigFileTypeHandler.read(spec, dir.resolve("bad.toml"));
        assertEquals(3, (int) fixed.get("value"));
        fixed.close();
    }

    @Test
    void preloadConfigGetsADetachedFmlConfigForItsEvents() {
        OneValueSpec spec = new OneValueSpec();
        LegacyModConfig cfg = new LegacyModConfig(ModConfig.Type.COMMON, spec, null, "lctest-detached.toml");
        IConfigEvent event = IConfigEvent.loading(cfg);
        assertInstanceOf(ModConfigEvent.Loading.class, event.event());
        ModConfig fml = event.getConfig();
        assertEquals("lctest-detached.toml", fml.getFileName());
        assertSame(spec, fml.getSpec());
        assertSame(cfg, LegacyModConfig.wrapperOf(fml));
        assertSame(fml, LegacyModConfig.modConfigOf(cfg)); // made once
        assertSame(fml, LegacyModConfig.modConfigOfSpec(spec));
    }

    @Test
    void acceptConfigHandsTheDataToTheSpec() {
        OneValueSpec spec = new OneValueSpec();
        new LegacyModConfig(ModConfig.Type.COMMON, spec, null, "lctest-accept.toml");
        CommentedConfig data = CommentedConfig.inMemory();
        data.set("value", 9);
        FacadeCompat.acceptConfig(spec, data);
        assertNotNull(spec.accepted);
        assertEquals(9, (int) spec.accepted.config().get("value"));
        // the mod's config object reads the data back (getConfigData on a moved subclass)
        assertEquals(9, (int) RoundCompat.getConfigData(LegacyModConfig.wrapperOf(LegacyModConfig.modConfigOfSpec(spec))).get("value"));
    }

    @Test
    void searchRegistryKeysOfModsBuildTheirTrees() {
        LegacySearchRegistry registry = new LegacySearchRegistry();
        LegacySearchRegistry.Key<String> key = new LegacySearchRegistry.Key<>();
        registry.register(key, (LegacySearchRegistry.TreeBuilderSupplier<String>) list -> SearchTree.plainText(list, s -> java.util.stream.Stream.of(s)));
        assertTrue(registry.getTree(key).search("app").isEmpty());
        registry.populate(key, List.of("apple", "banana"));
        assertEquals(List.of("apple"), registry.getTree(key).search("app"));
        assertTrue(registry.getTree(new LegacySearchRegistry.Key<String>()).search("a").isEmpty());
    }
}
