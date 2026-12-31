package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Lines1122;

/** A 1.12.2 mod's boat floats, rows and follows the server as EntityBoat did. */
class OwnBoat1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static Lines1122.Skiff skiff(BlockState below, double y) throws ReflectiveOperationException {
        Map<BlockPos, BlockState> states = new HashMap<>();
        if (below != null) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) states.put(new BlockPos(x, 63, z), below);
        var boat = HostedMob1122.thing(Lines1122.Skiff.class, BlocksLevel.of(states).withWorldData().withServer().withDamage());
        boat.setSize(1.375F, 0.5625F);
        boat.setPosition(0.5, y, 0.5);
        return boat;
    }

    /** Tags are not bound in a unit test. */
    private static void withWater(ThrowingRunnable run) throws Exception {
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        var holders = java.util.List.of(Fluids.WATER.builtInRegistryHolder(), Fluids.FLOWING_WATER.builtInRegistryHolder());
        for (var holder : holders) bind.invoke(holder, java.util.List.of(FluidTags.WATER));
        try {
            run.run();
        } finally {
            for (var holder : holders) bind.invoke(holder, java.util.List.of());
        }
    }

    interface ThrowingRunnable {
        void run() throws Exception;
    }

    @Test
    void itKnowsWhereItIs() throws Exception {
        withWater(() -> {
            assertEquals(EntityBoat.Status.IN_AIR, skiff(null, 70).getBoatStatus());
            assertEquals(EntityBoat.Status.ON_LAND, skiff(Blocks.STONE.defaultBlockState(), 64).getBoatStatus());
            assertEquals(EntityBoat.Status.IN_WATER, skiff(Blocks.WATER.defaultBlockState(), 63.5).getBoatStatus());
            assertEquals(EntityBoat.Status.UNDER_WATER, skiff(Blocks.WATER.defaultBlockState(), 63.1).getBoatStatus());
            var flowing = Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 1);
            assertEquals(EntityBoat.Status.UNDER_FLOWING_WATER, skiff(flowing, 63.1).getBoatStatus());
        });
    }

    /** 1.12.2's boat asked for the material: a 1.7.10 mod's liquid of the water material carries it, its lava does not. */
    @Test
    void anOlderModsWaterIsWater() throws Exception {
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        BlockState[] made = new BlockState[2];
        for (int i = 0; i < 2; i++) {
            var block = new legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidClassic(new legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid("boated" + i),
                    i == 0 ? legacyconnector.v1_7_10.net.minecraft.block.material.Material.water : legacyconnector.v1_7_10.net.minecraft.block.material.Material.lava);
            var modern = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.create(block).block();
            block.mcc$modern = modern;
            made[i] = modern.defaultBlockState();
        }
        withWater(() -> {
            var boat = skiff(made[0], 63.5);
            assertEquals(EntityBoat.Status.IN_WATER, boat.getBoatStatus());
            assertEquals(EntityBoat.Status.UNDER_WATER, skiff(made[0], 63.1).getBoatStatus());
            // its hull ends in the upper ninth of the cell: under water only where more of the liquid lies above
            assertEquals(EntityBoat.Status.IN_WATER, skiff(made[0], 63.35).getBoatStatus());
            var deep = skiff(made[0], 63.35);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) ((BlocksLevel) deep.mcc$entity.level()).put(new BlockPos(x, 64, z), made[0]);
            assertEquals(EntityBoat.Status.UNDER_WATER, deep.getBoatStatus());
            assertEquals(EntityBoat.Status.IN_AIR, skiff(made[1], 63.5).getBoatStatus());
        });
    }

    @Test
    void waterLiftsIt() throws Exception {
        withWater(() -> {
            var boat = skiff(Blocks.WATER.defaultBlockState(), 63.5);
            EntityBoat.mcc$set$status(boat, boat.getBoatStatus());
            Entity.mcc$set$motionX(boat, 1.0);
            Entity.mcc$set$motionY(boat, 0.0);
            boat.drift();
            double lift = ((63 + 8.0F / 9.0F) - 63.5) / 0.5625F;
            assertEquals((-0.03999999910593033 + lift * 0.06153846016296973) * 0.75, Entity.mcc$get$motionY(boat), 1e-6);
            assertEquals(0.9, Entity.mcc$get$motionX(boat), 1e-6);
        });
    }

    @Test
    void theKeysRowIt() throws Exception {
        var boat = skiff(null, 70);
        boat.updateInputs(false, false, true, true);
        boat.row();
        assertEquals(0.035, Entity.mcc$get$motionZ(boat), 1e-6);
        boat.updateInputs(true, false, false, false);
        boat.row();
        assertEquals(-1.0F, Entity.mcc$get$rotationYaw(boat), 1e-6);
    }

    @Test
    void itFollowsTheServerInTenTicks() throws Exception {
        var boat = skiff(null, 70);
        assertEquals(0.5, boat.mcc$bound(0, 0.5));
        boat.setPositionAndRotationDirect(10.5, 70, 0.5, 90.0F, 0.0F, 3, false);
        assertEquals(10.5, boat.mcc$bound(0, 0.5));
        assertEquals(0.5, boat.mcc$entity.getX());
    }

    @Test
    void theClientsAreTold() throws Exception {
        var boat = skiff(null, 70);
        boat.setBoatType(EntityBoat.Type.BIRCH);
        boat.setDamageTaken(3.0F);
        assertEquals(EntityBoat.Type.BIRCH, boat.getBoatType());
        assertEquals(3.0F, boat.getDamageTaken());
        assertTrue(boat.getDataManager().isDirty());
        assertEquals(6, boat.getDataManager().getAll().size());
    }

    @Test
    void aRocketLooksWhereItFlies() throws Exception {
        var rocket = HostedMob1122.thing(Lines1122.Rocket.class, BlocksLevel.of(Map.of()).withWorldData().withServer());
        Entity.mcc$set$rotationYaw(rocket, 0.0F);
        Entity.mcc$set$prevRotationYaw(rocket, 0.0F);
        rocket.mcc$entity.lerpMotion(1.0, 0.0, 0.0);
        assertEquals(90.0F, Entity.mcc$get$rotationYaw(rocket), 1e-3);
        assertEquals(1.0, Entity.mcc$get$motionX(rocket), 1e-9);
    }
}
