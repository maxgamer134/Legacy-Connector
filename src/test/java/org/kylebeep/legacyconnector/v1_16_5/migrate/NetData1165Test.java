package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.storage.loot.providers.number.BinomialDistributionGenerator;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.world.InteractionHand;
import static org.junit.jupiter.api.Assertions.assertNull;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** Round 10 (net / chunk / server / data): RewindableStream and the collision statics, boss bar packets, 1.16 loot number JSON. */
class NetData1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void rewindableStreamReplaysAndReadsLazily() {
        int[] pulled = {0};
        RewindableStream1165<Integer> s = new RewindableStream1165<>(Stream.of(1, 2, 3).peek(i -> pulled[0]++));
        assertEquals(1, s.getStream().findFirst().orElseThrow());
        assertEquals(1, pulled[0], "read lazily");
        assertEquals(List.of(1, 2, 3), s.getStream().toList());
        assertEquals(List.of(1, 2, 3), s.getStream().toList(), "replayed from the cache");
        assertEquals(3, pulled[0]);
    }

    @Test
    void collideBoundingBoxClipsByTheShapes() {
        VoxelShape floor = Shapes.create(new AABB(-5, -1, -5, 5, 0, 5));
        VoxelShape wall = Shapes.create(new AABB(1, 0, -5, 2, 5, 5));
        AABB box = new AABB(0, 0, 0, 0.5, 1, 0.5);
        Vec3 moved = RewindableStream1165.collideBoundingBoxLegacy(new Vec3(2, -1, 0), box, new RewindableStream1165<>(Stream.of(floor, wall)));
        assertEquals(0.0, moved.y, 1e-9, "the floor stops the fall");
        assertEquals(0.5, moved.x, 1e-9, "the wall stops the box at x = 1");
        assertEquals(0.0, moved.z, 1e-9);
    }

    @Test
    void bossPacketsPerOperationAndTheirValues() {
        ServerBossEvent event = new ServerBossEvent(Component.literal("Boss"), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        event.setProgress(0.25F);
        event.setDarkenScreen(true);
        var add = BossEvent1165.packet(BossEvent1165.Operation.ADD, event);
        assertEquals(event.getId(), BossEvent1165.id(add));
        assertEquals("Boss", BossEvent1165.name(add).getString());
        assertEquals(0.25F, BossEvent1165.progress(add));
        assertEquals(BossEvent.BossBarColor.RED, BossEvent1165.color(add));
        assertEquals(BossEvent.BossBarOverlay.NOTCHED_10, BossEvent1165.overlay(add));
        assertTrue(BossEvent1165.darkenScreen(add));
        for (BossEvent1165.Operation op : BossEvent1165.Operation.values()) {
            assertEquals(event.getId(), BossEvent1165.id(BossEvent1165.packet(op, event)), op.name());
        }
        assertEquals(List.of("ADD", "REMOVE", "UPDATE_PCT", "UPDATE_NAME", "UPDATE_STYLE", "UPDATE_PROPERTIES"),
                Stream.of(BossEvent1165.Operation.values()).map(Enum::name).toList(), "1.16's order (mods switch on the ordinal)");
    }

    @Test
    void lootNumbersRead116Json() {
        assertInstanceOf(ConstantValue.class, NumberProviders1165.deserialize(JsonParser.parseString("3"), null));
        var uniform = NumberProviders1165.deserialize(JsonParser.parseString("{\"min\": 1, \"max\": 4}"), null);
        assertInstanceOf(UniformGenerator.class, uniform, "1.16's untyped range is uniform");
        assertInstanceOf(BinomialDistributionGenerator.class,
                NumberProviders1165.deserialize(JsonParser.parseString("{\"type\": \"minecraft:binomial\", \"n\": 3, \"p\": 0.5}"), null));
        var json = NumberProviders1165.serialize(uniform, null);
        assertEquals("minecraft:uniform", json.getAsJsonObject().get("type").getAsString());
        assertInstanceOf(UniformGenerator.class, NumberProviders1165.deserialize(json, null), "round trip");
    }

    /** A 1.16 mod's own map data: {@code super(name)}, {@code setOrigin}, {@code super.load(tag)} on the opened 1.21.1 class. */
    static final class ModMap extends MapItemSavedData {
        ModMap() {
            super(MapData1165.noCentre(), MapData1165.noCentre(), MapData1165.noScale(), false, false, false, MapData1165.noDimension());
        }
    }

    @Test
    void mapDataSubclassBuildsSetsOriginAndLoads() {
        ModMap map = new ModMap();
        assertEquals(0, map.centerX);
        MapData1165.setOrigin(map, 100, -300, 0);
        assertEquals(128, map.centerX, "1.16 grid cell centre");
        assertEquals(-256, map.centerZ);
        MapData1165.setOrigin(map, 0, 0, 2);
        assertEquals(192, map.centerX, "scale 2: cells of 512");

        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        MapItemSavedData saved = MapItemSavedData.createFresh(1000, -2000, (byte) 1, true, false, Level.NETHER);
        saved.setColor(3, 4, (byte) 17);
        CompoundTag tag = saved.save(new CompoundTag(), registries);
        ModMap loaded = new ModMap();
        MapData1165.load(loaded, tag);
        assertEquals(saved.centerX, loaded.centerX);
        assertEquals(saved.centerZ, loaded.centerZ);
        assertEquals(1, loaded.scale);
        assertEquals(Level.NETHER, loaded.dimension);
        assertTrue(loaded.trackingPosition);
        assertEquals(17, loaded.colors[3 + 4 * 128]);
        assertInstanceOf(ModMap.class, loaded, "the mod's own class keeps its state");
    }

    /** A 1.16 mod's own interact packet: {@code super()} then {@code read(buf)}, and {@code super(entity, hand, sneaking)} then {@code write(buf)}. */
    static final class ModInteract extends ServerboundInteractPacket {
        ModInteract() {
            super(Interact1165.noEntity(), false, Interact1165.noAction());
        }

        ModInteract(int entity, InteractionHand hand, boolean sneaking) {
            super(entity, sneaking, Interact1165.interaction(hand));
        }
    }

    @Test
    void interactPacketSubclassWritesAndReadsBack() {
        ModInteract empty = new ModInteract();
        assertNull(Packets1165.getAction(empty), "1.16's empty packet has no action");

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new ModInteract(42, InteractionHand.OFF_HAND, true).write(buf);
        Interact1165.read(empty, buf);
        assertEquals(42, empty.entityId);
        assertTrue(empty.usingSecondaryAction());
        assertEquals(InteractAction1165.INTERACT, Packets1165.getAction(empty));
        assertEquals(InteractionHand.OFF_HAND, Packets1165.getHand(empty));
        assertEquals(0, buf.readableBytes(), "the whole packet was read");

        FriendlyByteBuf attack = new FriendlyByteBuf(Unpooled.buffer());
        new ServerboundInteractPacket(7, false, Interact1165.attack()).write(attack);
        ModInteract read = new ModInteract();
        Interact1165.read(read, attack);
        assertEquals(InteractAction1165.ATTACK, Packets1165.getAction(read));
        assertNull(Packets1165.getHand(read));
    }

    @Test
    void emptyPacketConstructorsTakeTheDefaults() {
        // block entity data and particles: 1.16's empty packet, the constructor a subclass's super() links to
        var be = new net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket(EmptyPackets1165.noPos(), EmptyPackets1165.noType(), EmptyPackets1165.noTag());
        assertNull(be.getPos());
        var particles = new net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket(EmptyPackets1165.noParticle(), false, 0, 0, 0, 0, 0, 0, 0, 0);
        assertEquals(0, particles.getCount());
        // the fields read(buf) fills are open (the codec round trip itself needs the game's synced registries: not run here)
        particles.count = 9;
        particles.particle = net.minecraft.core.particles.ParticleTypes.FLAME;
        assertEquals(9, particles.getCount());
        assertEquals(net.minecraft.core.particles.ParticleTypes.FLAME, particles.getParticle());
    }

    @Test
    void itemArgumentAndChunkStorageDefaults(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var input = new net.minecraft.commands.arguments.item.ItemArgument(Defaults1165.itemContext()).parse(new com.mojang.brigadier.StringReader("minecraft:stone"));
        assertEquals(net.minecraft.world.item.Items.STONE, input.getItem());
        java.io.File folder = dir.toFile();
        try (var storage = new net.minecraft.world.level.chunk.storage.ChunkStorage(Defaults1165.regionInfo(folder), Defaults1165.path(folder),
                net.minecraft.util.datafix.DataFixers.getDataFixer(), false)) {
            assertNull(storage.read(new net.minecraft.world.level.ChunkPos(0, 0)).join().orElse(null));
        }
    }
}
