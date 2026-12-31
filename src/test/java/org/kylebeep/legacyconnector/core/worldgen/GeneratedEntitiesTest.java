package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** What the game's chunk keeps of the entities a legacy generator put into its own. */
class GeneratedEntitiesTest {
    private static net.minecraft.core.MappedRegistry<net.minecraft.world.level.biome.Biome> biomes;
    private BlocksLevel level;
    private ProtoChunk chunk;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        biomes = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).listElements()
                .forEach(b -> biomes.register(b.key(), b.value(), net.minecraft.core.RegistrationInfo.BUILT_IN));
        biomes.freeze();
    }

    @BeforeEach
    void world() throws Exception {
        level = BlocksLevel.of(Map.of()).withWorldData();
        chunk = empty();
    }

    private static ProtoChunk empty() {
        return new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 256), biomes, null);
    }

    private Entity at(double x) {
        var entity = new Marker(EntityType.MARKER, level);
        entity.setPos(x, 40, 5);
        return entity;
    }

    private static void ride(Entity rider, Entity vehicle) throws Exception {
        Allocated.set(rider, Entity.class, "vehicle", vehicle);
        Allocated.set(vehicle, Entity.class, "passengers", ImmutableList.of(rider));
    }

    private List<CompoundTag> keep(Entity... entities) {
        GeneratedEntities.keep(chunk, List.of(entities), (entity, e) -> { throw new AssertionError(e); });
        return chunk.getEntities();
    }

    @Test
    void aRiderIsKeptOnceInsideWhatItRides() throws Exception {
        Entity rider = at(3), vehicle = at(3), other = at(9);
        ride(rider, vehicle);
        var kept = keep(rider, vehicle, other);
        assertEquals(List.of(vehicle.getUUID(), other.getUUID()), kept.stream().map(t -> t.getUUID("UUID")).toList());
        ListTag riders = kept.get(0).getList("Passengers", 10);
        assertEquals(1, riders.size());
        assertEquals(rider.getUUID(), riders.getCompound(0).getUUID("UUID"));
    }

    @Test
    void aRiderAddedAloneBringsWhatItRides() throws Exception {
        Entity rider = at(3), vehicle = at(3);
        ride(rider, vehicle);
        var kept = keep(rider);
        assertEquals(List.of(vehicle.getUUID()), kept.stream().map(t -> t.getUUID("UUID")).toList());
        assertEquals(1, kept.get(0).getList("Passengers", 10).size());
    }

    /** The game writes an unfinished chunk's list as it is and reads it back into the new one; the terrain step that filled it is not run again. */
    @Test
    void savedUnfinishedAndLoadedAgainItIsThereOnce() throws Exception {
        Entity one = at(3);
        var written = new ListTag();
        written.addAll(keep(one));
        var again = empty();
        for (int i = 0; i < written.size(); i++) again.addEntity(written.getCompound(i).copy());
        var made = new ArrayList<Entity>();
        EntityType.loadEntitiesRecursive(again.getEntities(), level).forEach(made::add);
        assertEquals(List.of(one.getUUID()), made.stream().map(Entity::getUUID).toList());

        ClassNode game = new ClassNode();
        try (var in = GeneratedEntitiesTest.class.getClassLoader().getResourceAsStream("net/minecraft/world/level/chunk/storage/ChunkSerializer.class")) {
            new ClassReader(in).accept(game, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertEquals(1, calls(game, "write", "getEntities"), "written once");
        assertEquals(1, calls(game, "read", "addEntity"), "read once");
    }

    private static int calls(ClassNode game, String in, String name) {
        int n = 0;
        for (var m : game.methods) {
            if (m.name.equals(in)) for (var i : m.instructions) if (i instanceof MethodInsnNode c && c.name.equals(name) && c.owner.endsWith("/ProtoChunk")) n++;
        }
        return n;
    }
}
