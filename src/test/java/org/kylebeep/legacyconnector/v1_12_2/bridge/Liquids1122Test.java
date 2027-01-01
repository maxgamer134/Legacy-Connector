package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.objects.Object2DoubleArrayMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.material.MapColor;
import legacyconnector.v1_12_2.net.minecraft.block.material.MaterialLiquid;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.BlockFluidClassic;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.MaterialLava;

/** What a 1.12.2 mod's liquid is to the game's own entities, by the material of its block (World.handleMaterialAcceleration, World.isMaterialInBB). */
class Liquids1122Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);
    private static BlockState slagBlock;
    private static FluidType brine, slag, goo, unplaced;

    @BeforeAll
    static void boot() throws Exception {
        RegistryOverride1122Test.bootstrap();
        GameForTests.entities();
        GameForTests.living();
        brine = type("lcliquidsbrine", Material.WATER);
        slag = type("lcliquidsslag", Material.LAVA);
        goo = type("lcliquidsgoo", new MaterialLiquid(MapColor.GREEN));
        unplaced = type("lcliquidsunplaced", null);
        var block = FluidRegistry.getFluid("lcliquidsslag").getBlock();
        block.setRegistryName(new ResourceLocation("lcliquids", "slag"));
        Registries1122.BLOCKS.register(block);
        slagBlock = BlockBridge1122.modern(block).defaultBlockState();
    }

    @AfterAll
    static void freezeAgain() {
        RegistryOverride1122Test.freezeAgain();
    }

    private static FluidType type(String name, Material material) throws ReflectiveOperationException {
        var fluid = new Fluid(name, new ResourceLocation("test", "still"), new ResourceLocation("test", "flow")).setViscosity(6000);
        FluidRegistry.registerFluid(fluid);
        FluidType made = null;
        for (var c : FluidBridge1122.class.getDeclaredClasses()) {
            if (!c.getSimpleName().equals("LegacyFluidType")) continue;
            var how = c.getDeclaredConstructor(String.class, Fluid.class);
            how.setAccessible(true);
            made = (FluidType) how.newInstance(name, fluid);
        }
        if (material != null) new BlockFluidClassic(fluid, material); // after the type, as mods do
        return made;
    }

    private static Object2DoubleArrayMap<FluidType> found(Object... typesAndDepths) {
        var out = new Object2DoubleArrayMap<FluidType>();
        for (int i = 0; i < typesAndDepths.length; i += 2) out.put((FluidType) typesAndDepths[i], (double) typesAndDepths[i + 1]);
        return out;
    }

    private static BlocksLevel level(BlockState state) throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of(AT, state)).withWorldData().withDamage().withServer();
    }

    private static <E extends Entity> E at(double y, E entity) {
        entity.setPos(3.5, y, 5.5);
        return entity;
    }

    /** The game's own fluids stay as found; a mod's is water by its material or nothing the game knows. */
    @Test
    void aModsLiquidIsWhatItsMaterialSays() throws ReflectiveOperationException {
        var pig = new Pig(EntityType.PIG, level(Blocks.AIR.defaultBlockState()));
        var games = NeoForgeMod.WATER_TYPE.value();
        var around = found(games, 0.3, goo, 0.9, brine, 0.5, slag, 0.8, unplaced, 0.7);
        assertEquals(0.5, FluidBridge1122.takeOut(pig, around));
        assertEquals(java.util.Set.of(games), around.keySet());
        assertEquals(0.3, around.getDouble(games));
        assertEquals(0, FluidBridge1122.takeOut(pig, found(slag, 0.8)), "lava is looked for by its own rule");
        assertEquals(0, FluidBridge1122.takeOut(pig, found(goo, 0.8)));
        assertEquals(0, FluidBridge1122.takeOut(pig, found()));
    }

    /** Their own handleWaterMovement (orbs) and update (carts) knew no more of water than its push. */
    @Test
    void orbsAndCartsAreOnlyPushed() throws ReflectiveOperationException {
        var level = level(Blocks.AIR.defaultBlockState());
        assertEquals(0, FluidBridge1122.takeOut(new net.minecraft.world.entity.ExperienceOrb(EntityType.EXPERIENCE_ORB, level), found(brine, 0.5)));
        assertEquals(0, FluidBridge1122.takeOut(new net.minecraft.world.entity.vehicle.Minecart(EntityType.MINECART, level), found(brine, 0.5)));
        assertEquals(0.5, FluidBridge1122.takeOut(new net.minecraft.world.entity.projectile.Arrow(EntityType.ARROW, level), found(brine, 0.5)));
        assertEquals(0.5, FluidBridge1122.takeOut(new net.minecraft.world.entity.item.ItemEntity(EntityType.ITEM, level), found(brine, 0.5)));
    }

    /** Pushed by 0.014 whatever the viscosity, swum and drowned in: water alone. */
    @Test
    void onlyWaterPushesAndDrowns() throws ReflectiveOperationException {
        var pig = new Pig(EntityType.PIG, level(Blocks.AIR.defaultBlockState()));
        for (var type : new FluidType[] {brine, slag, goo, unplaced}) {
            boolean water = type == brine;
            assertEquals(water, FluidBridge1122.isWaterType(type));
            assertEquals(water, type.canPushEntity(pig));
            assertEquals(water, type.canSwim(pig));
            assertEquals(water, type.canDrownIn(pig));
        }
        assertEquals(0.014, brine.motionScale(pig));
    }

    /** Entity.isInLava: the box without 0.4 at its ends, the whole block. */
    @Test
    void aBlockOfTheLavaMaterialIsLava() throws ReflectiveOperationException {
        assertTrue(MaterialLava.isLava(slagBlock));
        var level = level(slagBlock);
        assertEquals(0.7, MaterialLava.depth(at(70.3, new Pig(EntityType.PIG, level))), 1e-6);
        assertEquals(0, MaterialLava.depth(at(70.61, new Pig(EntityType.PIG, level))));
        assertEquals(0, MaterialLava.depth(at(70.3, new net.minecraft.world.entity.item.PrimedTnt(EntityType.TNT, level))), "it never asked");
        assertFalse(MaterialLava.isLava(Blocks.LAVA.defaultBlockState()), "the game finds its own");
        assertEquals(net.minecraft.world.level.pathfinder.PathType.LAVA, slagBlock.getBlockPathType(level, AT, null));
    }
}
