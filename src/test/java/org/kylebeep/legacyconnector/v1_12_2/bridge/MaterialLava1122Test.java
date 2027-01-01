package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.BlockFluidClassic;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.MaterialLava;

/** EntityItem.onUpdate of 1.12.2 in a mod's lava. */
class MaterialLava1122Test {
    private static final Vec3 MOVES = new Vec3(0.1, -0.2, 0.3);
    private static BlocksLevel level;

    @BeforeAll
    static void boot() throws Exception {
        RegistryOverride1122Test.bootstrap();
        GameForTests.entities();
        var block = new BlockFluidClassic(new Fluid("lchopslag", new ResourceLocation("test", "still"), new ResourceLocation("test", "flow")), Material.LAVA);
        block.setRegistryName(new ResourceLocation("lchop", "slag"));
        Registries1122.BLOCKS.register(block);
        level = BlocksLevel.of(Map.of(new BlockPos(3, 70, 5), BlockBridge1122.modern(block).defaultBlockState())).withWorldData().withDamage().withServer();
    }

    @AfterAll
    static void freezeAgain() {
        RegistryOverride1122Test.freezeAgain();
    }

    private static Vec3 ticked(double y, int tick, double from) {
        var item = new ItemEntity(EntityType.ITEM, level);
        item.setPos(3.5, y, 5.5);
        item.xo = 3.5;
        item.yo = from;
        item.zo = 5.5;
        item.tickCount = tick;
        item.setDeltaMovement(MOVES);
        MaterialLava.itemTick(item);
        return item.getDeltaMovement();
    }

    /** Its position is its feet, which 1.7.10 had half its height higher: at 70.95 the lava still throws it. */
    @Test
    void anItemIsThrownByTheCellItsFeetAreIn() {
        assertEquals(0.2 * 0.98, ticked(70.5, 25, 70.5).y, 1e-6);
        assertEquals(0.2 * 0.98, ticked(70.95, 25, 70.95).y, 1e-6);
        assertEquals(0.2 * 0.98, ticked(70.95, 1, 71.1).y, 1e-6, "it came into another cell");
        assertEquals(MOVES, ticked(70.5, 24, 70.6));
        assertEquals(MOVES, ticked(71.05, 25, 71.05));
        assertEquals(MOVES, ticked(69.95, 25, 69.95), "its middle is in the lava, its feet are not");
    }
}
