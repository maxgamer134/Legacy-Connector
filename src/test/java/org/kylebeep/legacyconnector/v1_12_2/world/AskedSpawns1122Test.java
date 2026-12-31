package org.kylebeep.legacyconnector.v1_12_2.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.EmptyBlocks;

/** A mod that asks the world for a spawn gets the list as the PotentialSpawns listeners left it, in 1.12.2 and in 1.7.10. */
class AskedSpawns1122Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.entities();
    }

    private static final legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.SpawnListEntry BLAZE =
            new legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityBlaze.class, 10, 2, 3);
    private static final legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry OLD_BLAZE =
            new legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityBlaze.class, 10, 2, 3);

    public static class Listener {
        boolean refuse;

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void spawns(legacyconnector.v1_12_2.net.minecraftforge.event.world.WorldEvent.PotentialSpawns event) {
            event.getList().add(BLAZE);
            if (refuse) event.setCanceled(true);
        }
    }

    public static class OldListener {
        boolean refuse;

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void spawns(legacyconnector.v1_7_10.net.minecraftforge.event.world.WorldEvent.PotentialSpawns event) {
            event.list.add(OLD_BLAZE);
            if (refuse) event.setCanceled(true);
        }
    }

    @Test
    void theListenersAreAsked1122() throws Exception {
        var world = new legacyconnector.v1_12_2.net.minecraft.world.WorldServer(EmptyBlocks.level()) {
            @Override
            public List<legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.SpawnListEntry> mcc$possibleCreatures(
                    legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType type, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
                return List.of();
            }
        };
        var type = legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType.MONSTER;
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 64, 0);
        assertNull(world.getSpawnListEntryForTypeAt(type, at));
        var listener = new Listener();
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(listener);
        try {
            assertSame(BLAZE, world.getSpawnListEntryForTypeAt(type, at));
            assertTrue(world.canCreatureTypeSpawnHere(type, BLAZE, at));
            listener.refuse = true;
            assertNull(world.getSpawnListEntryForTypeAt(type, at));
            assertFalse(world.canCreatureTypeSpawnHere(type, BLAZE, at));
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }

    @Test
    void theListenersAreAsked1710() throws Exception {
        var world = new legacyconnector.v1_7_10.net.minecraft.world.WorldServer(EmptyBlocks.level()) {
            @Override
            public legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase getBiomeGenForCoords(int x, int z) {
                return null;
            }
        };
        var type = legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.monster;
        assertNull(world.spawnRandomCreature(type, 0, 64, 0));
        var listener = new OldListener();
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(listener);
        try {
            assertSame(OLD_BLAZE, world.spawnRandomCreature(type, 0, 64, 0));
            listener.refuse = true;
            assertNull(world.spawnRandomCreature(type, 0, 64, 0));
        } finally {
            legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }
}
