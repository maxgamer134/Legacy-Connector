package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.BlockWorld1710;
import testmod1710.LostKinds1710;

/** 1.7.10's block questions reach the override a mod gave, or the original default: soil, plant support and tile entities. */
class LostDefaults1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    /** Air at 0,64,0 and around it, on the given soil. */
    private static BlockWorld1710 on(Block soil) {
        var world = new BlockWorld1710();
        for (var at : List.of(List.of(0, 64, 0), List.of(1, 64, 0), List.of(-1, 64, 0), List.of(0, 64, 1), List.of(0, 64, -1))) world.blocks.put(at, Blocks.air);
        world.blocks.put(List.of(0, 63, 0), soil);
        return world;
    }

    private static boolean places(Block plant, Block soil) {
        return plant.canPlaceBlockAt(on(soil), 0, 64, 0);
    }

    @Test
    void placingAsksWhetherThePlantCanStay() {
        var plant = new LostKinds1710.Choosy();
        plant.stays = false;
        assertFalse(places(plant, Blocks.grass), "it said it cannot stay");
        plant.stays = true;
        assertTrue(places(plant, Blocks.stone), "it said it can stay");
    }

    @Test
    void aModsSoilHoldsAPlant() {
        var plant = new LostKinds1710.Bush();
        var soil = new LostKinds1710.Soil();
        assertTrue(places(plant, soil));
        assertTrue(plant.canBlockStay(on(soil), 0, 64, 0));
    }

    @Test
    void aNetherPlantStandsOnSoulSand() {
        var plant = new LostKinds1710.NetherPlant();
        assertTrue(places(plant, Blocks.soul_sand));
        assertTrue(plant.canBlockStay(on(Blocks.soul_sand), 0, 64, 0));
        assertFalse(places(plant, Blocks.stone));
    }

    /** Held before the repair as well: a guard. */
    @Test
    void anOrdinaryPlantKeepsItsSoils() {
        var plant = new LostKinds1710.Bush();
        assertTrue(places(plant, Blocks.grass));
        assertTrue(places(plant, Blocks.dirt));
        assertTrue(places(plant, Blocks.farmland));
        assertFalse(places(plant, Blocks.stone));
        assertFalse(places(plant, Blocks.soul_sand));
    }

    @Test
    void aCactusAsksTheBlockBelow() {
        var cactus = new LostKinds1710.Cactus();
        assertTrue(cactus.canBlockStay(on(new LostKinds1710.Soil()), 0, 64, 0));
        assertTrue(cactus.canBlockStay(on(Blocks.sand), 0, 64, 0));
        assertFalse(cactus.canBlockStay(on(Blocks.stone), 0, 64, 0));
    }

    @Test
    void theFormWithoutMetadataAsksTheOneWithIt() {
        assertTrue(new LostKinds1710.ByMeta().hasTileEntity());
        assertTrue(new LostKinds1710.ByMeta().hasTileEntity(0));
        assertTrue(new LostKinds1710.Provider().hasTileEntity());
        assertTrue(new LostKinds1710.Provider().hasTileEntity(3));
        assertFalse(new LostKinds1710.Plain().hasTileEntity());
        assertFalse(new LostKinds1710.Plain().hasTileEntity(0));
    }
}
