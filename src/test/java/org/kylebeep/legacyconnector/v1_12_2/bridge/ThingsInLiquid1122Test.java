package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's arrows and dropped items in the liquids of 1.12.2 mods, which are fluids of the modern game, but not its water and lava. */
class ThingsInLiquid1122Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);
    private static final Vec3 MOVES = new Vec3(0.1, -0.2, 0.3);

    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    @SuppressWarnings("unchecked")
    private static List<FluidType> like(String name) throws ReflectiveOperationException {
        var f = FluidBridge1122.class.getDeclaredField(name);
        f.setAccessible(true);
        return (List<FluidType>) f.get(null);
    }

    private static FluidType type(String name) throws ReflectiveOperationException {
        for (var c : FluidBridge1122.class.getDeclaredClasses()) {
            if (!c.getSimpleName().equals("LegacyFluidType")) continue;
            var made = c.getDeclaredConstructor(String.class, Fluid.class);
            made.setAccessible(true);
            return (FluidType) made.newInstance(name, new Fluid(name, new ResourceLocation("test", "still"), new ResourceLocation("test", "flow")));
        }
        throw new AssertionError("no fluid type");
    }

    @SuppressWarnings("unchecked")
    private static void stands(Entity entity, FluidType type) throws ReflectiveOperationException {
        var f = Entity.class.getDeclaredField("forgeFluidTypeHeight");
        f.setAccessible(true);
        ((Object2DoubleMap<FluidType>) f.get(entity)).put(type, 1.0D);
    }

    private static BlocksLevel level(net.minecraft.world.level.block.Block block) throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of(AT, block.defaultBlockState())).withWorldData().withDamage().withServer();
    }

    private static ItemEntity item(BlocksLevel level, int tick) {
        var item = new ItemEntity(EntityType.ITEM, level);
        item.setPos(3.5, 70.25, 5.5);
        item.xo = 3.5;
        item.yo = 70.25;
        item.zo = 5.5;
        item.tickCount = tick;
        item.setDeltaMovement(MOVES);
        return item;
    }

    /** The answer by which the game's arrows, thrown things and fireballs keep 0.6 or 0.8 of their motion instead of 0.99. */
    @Test
    void anArrowIsInAModsWater() throws ReflectiveOperationException {
        var level = level(Blocks.AIR);
        var brine = type("thingsbrine");
        var slag = type("thingsslag");
        like("WATER_LIKE").add(brine);
        try {
            var arrow = new Arrow(EntityType.ARROW, level);
            assertFalse(FluidBridge1122.inWater(arrow));
            stands(arrow, slag);
            assertFalse(FluidBridge1122.inWater(arrow));
            stands(arrow, brine);
            assertTrue(FluidBridge1122.inWater(arrow));
            assertFalse(arrow.isInWater(), "which the game does not know");
        } finally {
            like("WATER_LIKE").remove(brine);
        }
    }

    /** Lava carried no item: it falls between its hops. Any other fluid of a mod keeps the modern movement. */
    @Test
    void anItemFallsInAModsLava() throws ReflectiveOperationException {
        var level = level(Blocks.AIR);
        var slag = type("fallslag");
        var item = item(level, 1);
        slag.setItemMovement(item);
        assertEquals(new Vec3(0.1 * 0.99F, -0.2 + 5.0E-4F, 0.3 * 0.99F).y, item.getDeltaMovement().y, 1e-6, "carried like in water");
        like("LAVA_LIKE").add(slag);
        try {
            item = item(level, 1);
            slag.setItemMovement(item);
            assertEquals(new Vec3(0.1, -0.24, 0.3).distanceTo(item.getDeltaMovement()), 0, 1e-6);
        } finally {
            like("LAVA_LIKE").remove(slag);
        }
    }

    /** The game's lava stands in for a mod's here. */
    @Test
    void anItemHopsOnAModsLava() throws ReflectiveOperationException {
        var melt = NeoForgeMod.LAVA_TYPE.value();
        var level = level(Blocks.LAVA);
        like("LAVA_LIKE").add(melt);
        try {
            for (int tick = 1; tick <= 50; tick++) {
                var item = item(level, tick);
                FluidBridge1122.itemInLava(item);
                if (tick % 25 == 0) assertEquals(0.2 * 0.98, item.getDeltaMovement().y, 1e-6);
                else assertEquals(MOVES, item.getDeltaMovement(), "tick " + tick);
            }
            var falls = item(level, 1);
            falls.yo = 71.1;
            FluidBridge1122.itemInLava(falls);
            assertEquals(0.2 * 0.98, falls.getDeltaMovement().y, 1e-6, "it came into another cell");
        } finally {
            like("LAVA_LIKE").remove(melt);
        }
    }

    /** With a mod's lava about, the game's own stays the game's. */
    @Test
    void theGamesLavaIsLeftAlone() throws ReflectiveOperationException {
        var slag = type("otherslag");
        like("LAVA_LIKE").add(slag);
        try {
            var item = item(level(Blocks.LAVA), 25);
            FluidBridge1122.itemInLava(item);
            assertEquals(MOVES, item.getDeltaMovement());
        } finally {
            like("LAVA_LIKE").remove(slag);
        }
    }
}
