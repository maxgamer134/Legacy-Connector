package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.netty.buffer.Unpooled;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AClientLevel;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyLevelType1152;

/** A client knows the type of its server's world by the name the mods of each old version have for it. */
class ToldWorldTypeTest {
    private static Islands1710 old;
    private static Islands1122 late;
    private static Islands1152 flattened;

    private static class Islands1710 extends legacyconnector.v1_7_10.net.minecraft.world.WorldType {
        Islands1710() {
            super("told_1710");
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider getChunkGenerator(legacyconnector.v1_7_10.net.minecraft.world.World world, String options) {
            throw new AssertionError("nobody makes land here");
        }
    }

    private static class Islands1122 extends legacyconnector.v1_12_2.net.minecraft.world.WorldType {
        Islands1122() {
            super("told_1122");
        }
    }

    private static class Islands1152 extends LegacyLevelType1152 {
        Islands1152() {
            super("told_1152");
        }
    }

    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        old = new Islands1710();
        late = new Islands1122();
        flattened = new Islands1152();
    }

    @AfterEach
    void left() {
        ToldWorldType.onLeft();
    }

    private static AClientLevel client(ResourceKey<Level> dimension) throws ReflectiveOperationException {
        var level = AClientLevel.of();
        Allocated.set(level, Level.class, "dimension", dimension);
        return level;
    }

    private static void told(String... pairs) {
        CompoundTag names = new CompoundTag();
        for (int i = 0; i < pairs.length; i += 2) names.putString(pairs[i], pairs[i + 1]);
        ToldWorldType.onServers(names);
    }

    private static legacyconnector.v1_7_10.net.minecraft.world.World world1710(Level level) throws ReflectiveOperationException {
        var world = Allocated.of(legacyconnector.v1_7_10.net.minecraft.world.WorldServer.class);
        Allocated.set(world, legacyconnector.v1_7_10.net.minecraft.world.World.class, "mcc$level", new RegionRef(level));
        return world;
    }

    @Test
    void everyVersionsModsKnowTheirOwnType() throws ReflectiveOperationException {
        told("1.7.10", "told_1710", "1.12.2", "told_1122", "1.15.2", "told_1152");
        for (var dimension : java.util.List.of(Level.OVERWORLD, Level.NETHER)) {
            var level = client(dimension);
            assertSame(old, new legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo(world1710(level)).getTerrainType());
            assertSame(late, legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo.mcc$of(level).getTerrainType());
            assertSame(flattened, LegacyLevelType1152.of(level));
        }
    }

    @Test
    void aNameNobodyKnowsIsTheDefaultType() throws ReflectiveOperationException {
        told("1.7.10", "not here", "1.12.2", "not here", "1.15.2", "not here");
        var level = client(Level.OVERWORLD);
        assertSame(legacyconnector.v1_7_10.net.minecraft.world.WorldType.DEFAULT, new legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo(world1710(level)).getTerrainType());
        assertSame(legacyconnector.v1_12_2.net.minecraft.world.WorldType.DEFAULT, legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo.mcc$of(level).getTerrainType());
        assertSame(LegacyLevelType1152.NORMAL, LegacyLevelType1152.of(level));
    }

    @Test
    void aLevelKeepsItsTypeWhileThePlayerLeavesAndTheNextHasNone() throws ReflectiveOperationException {
        told("1.12.2", "told_1122");
        var level = client(Level.OVERWORLD);
        assertEquals("told_1122", ToldWorldType.name("1.12.2", level));
        ToldWorldType.onLeft();
        assertEquals("told_1122", ToldWorldType.name("1.12.2", level));
        assertNull(ToldWorldType.name("1.12.2", client(Level.OVERWORLD)));
    }

    @Test
    void aFlatWorldOfAServerWithoutTheLayerIsFlat() throws ReflectiveOperationException {
        var level = client(Level.OVERWORLD);
        assertFalse(ToldWorldType.flat(level));
        Allocated.set(level, net.minecraft.client.multiplayer.ClientLevel.class, "clientLevelData",
                new net.minecraft.client.multiplayer.ClientLevel.ClientLevelData(net.minecraft.world.Difficulty.NORMAL, false, true));
        assertSame(legacyconnector.v1_7_10.net.minecraft.world.WorldType.FLAT, new legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo(world1710(level)).getTerrainType());
        assertSame(legacyconnector.v1_12_2.net.minecraft.world.WorldType.FLAT, legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo.mcc$of(level).getTerrainType());
        assertSame(LegacyLevelType1152.FLAT, LegacyLevelType1152.of(level));
    }

    @Test
    void aClientsChangeStaysItsOwn() throws ReflectiveOperationException {
        var server = legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo.mcc$overworldType;
        var level = client(Level.OVERWORLD);
        var info = new legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo(world1710(level));
        info.setTerrainType(old);
        assertSame(old, info.getTerrainType());
        assertSame(server, legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo.mcc$overworldType);
        legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo.mcc$of(level).setTerrainType(late);
        assertSame(late, legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo.mcc$of(level).getTerrainType());
    }

    /** 1.7.10's Nether of a world whose type makes its own land: it knows the type, and has the game's land and biomes. */
    @Test
    void anotherDimensionKnowsTheTypeAndKeepsItsLand() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of());
        Allocated.set(level, Level.class, "dimension", Level.NETHER);
        var before = legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo.mcc$overworldType;
        try {
            legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo.mcc$overworldType = old;
            var provider = legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.mcc$forLevel(Level.NETHER, false, true);
            provider.registerWorld(world1710(level));
            assertSame(old, provider.terrainType);
            assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager.WorldView.class, provider.worldChunkMgr);
        } finally {
            legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo.mcc$overworldType = before;
        }
    }

    @Test
    void oneFailingVersionDoesNotSilenceTheOthers() throws ReflectiveOperationException {
        var server = Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class);
        ToldWorldType.ask("test a", s -> "flat");
        ToldWorldType.ask("test b", s -> {
            throw new IllegalStateException("no world yet");
        });
        ToldWorldType.ask("test c", s -> null);
        try {
            CompoundTag names = ToldWorldType.toSend(server);
            assertEquals("flat", names.getString("test a"));
            assertFalse(names.contains("test b"));
            assertFalse(names.contains("test c"));
            FriendlyByteBuf wire = new FriendlyByteBuf(Unpooled.buffer());
            net.minecraft.network.codec.ByteBufCodecs.COMPOUND_TAG.encode(wire, names);
            assertEquals(names, net.minecraft.network.codec.ByteBufCodecs.COMPOUND_TAG.decode(wire));
        } finally {
            for (String version : new String[] {"test a", "test b", "test c"}) ToldWorldType.ask(version, s -> null);
        }
    }
}
