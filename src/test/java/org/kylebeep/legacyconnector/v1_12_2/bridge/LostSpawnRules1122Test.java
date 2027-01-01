package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.LostDefaults1122;

/** 1.12.2's defaults for a registered block: mobs spawn on its solid top, redstone runs through a normal cube. */
class LostSpawnRules1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static BlockState registered(Block legacy, String name) {
        legacy.setRegistryName(new ResourceLocation("lostspawn", name));
        BlockBridge1122.register(legacy);
        return BlockBridge1122.modern(legacy).defaultBlockState();
    }

    private static boolean spawns(BlockState state) {
        return state.isValidSpawn(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, EntityType.PIG);
    }

    private static boolean conducts(BlockState state) {
        return state.isRedstoneConductor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    @Test
    void aGlassCubeConductsNothingAndTakesNoSpawn() {
        var glass = registered(new Block(Material.GLASS), "glass");
        assertFalse(conducts(glass));
        assertFalse(spawns(glass));
    }

    @Test
    void aRockCubeDoesBoth() {
        var rock = registered(new Block(Material.ROCK), "rock");
        assertTrue(conducts(rock));
        assertTrue(spawns(rock));
    }

    @Test
    void theBlocksOwnAnswersCount() {
        var hollow = registered(new LostDefaults1122.Hollow(), "hollow");
        assertFalse(spawns(hollow));
        var insulator = registered(new LostDefaults1122.Insulator(), "insulator");
        assertFalse(conducts(insulator));
    }

    private static Boolean shuts(Block legacy, String name) {
        var state = registered(legacy, name);
        return ((org.kylebeep.legacyconnector.core.SolidFaces) state.getBlock()).mcc$shutsChest(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** What lies on a chest is asked for its solid bottom, whether or not redstone goes through it. */
    @Test
    void aSolidBottomKeepsAChestShut() {
        var power = new LostDefaults1122.PowerBlock();
        assertEquals(true, shuts(power, "power"));
        assertFalse(conducts(BlockBridge1122.modern(power).defaultBlockState()));
        assertEquals(true, shuts(new LostDefaults1122.GlassSlab(true), "two_slabs"));
        assertEquals(true, shuts(new LostDefaults1122.GlassSlab(false), "low_slab"));
        assertEquals(true, shuts(new Block(Material.ROCK), "lid_rock"));
        assertEquals(false, shuts(new Block(Material.GLASS), "lid_glass"));
        assertEquals(false, shuts(new LostDefaults1122.Hollow(), "lid_hollow"));
    }

    /** Forge asked a block under the game's own name whether it is a normal cube. */
    @Test
    void aBlockInAGameBlocksPlaceIsAskedForACube() {
        var power = new LostDefaults1122.PowerBlock();
        power.setRegistryName(new ResourceLocation("minecraft", "lostspawn_power"));
        assertFalse(power.doesSideBlockChestOpening(power.getDefaultState(), null, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.ORIGIN,
                legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.DOWN));
    }
}
