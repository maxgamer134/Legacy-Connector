package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.adapter.HostOverride;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore;
import testmod1122.EveryHookCallsSuper;

/**
 * A mod's block may ask the class it extends in any hook. Forge 1.12.2's Block.getFlammability is {@code Blocks.FIRE.getFlammability(this)}, a table (read
 * from its bytecode); ours asked the modern block, which asks the mod, until the stack overflowed.
 */
class SuperOfEveryBlockHook1122Test {
    private static final BlockPos AT = new BlockPos(8, 70, 8);
    private static int count;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static <T extends Block> T registered(T block) {
        block.setRegistryName(new ResourceLocation("callssuper", "block" + count++));
        BlockBridge1122.register(block);
        return block;
    }

    public static class Burning extends Block {
        public Burning() {
            super(Material.WOOD);
        }

        @Override
        public int getFlammability(IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, EnumFacing face) {
            return super.getFlammability(world, pos, face) + 1;
        }

        @Override
        public int getFireSpreadSpeed(IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, EnumFacing face) {
            return super.getFireSpreadSpeed(world, pos, face) + 2;
        }
    }

    @Test
    void theFireTableAnswersTheSuperCall() throws ReflectiveOperationException {
        var block = registered(new Burning());
        var state = BlockBridge1122.modern(block).defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withServer();
        assertEquals(1, state.getFlammability(level, AT, Direction.UP));
        assertEquals(2, state.getFireSpreadSpeed(level, AT, Direction.UP));
        Blocks.FIRE.setFireInfo(block, 30, 60);
        assertEquals(61, state.getFlammability(level, AT, Direction.UP));
        assertEquals(32, state.getFireSpreadSpeed(level, AT, Direction.UP));
        assertEquals(20, Blocks.PLANKS.getFlammability(WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(AT), EnumFacing.UP));
    }

    private static void everyHook(Block block) throws ReflectiveOperationException {
        registered(block);
        var modern = BlockBridge1122.modern(block);
        var state = modern.defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withServer().withWorldData().writable();
        var player = AServerPlayer.source(level);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(AT), Direction.UP, AT, false);
        List<Object> modernThings = List.of(level, state, AT, Direction.UP, player, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK), hit,
                net.minecraft.util.RandomSource.create(1), net.minecraft.world.phys.shapes.CollisionContext.empty(), net.minecraft.world.level.block.Blocks.STONE);
        List<Method> called = new ArrayList<>();
        for (Method m : Legacy1122BlockCore.class.getDeclaredMethods()) {
            if (!m.isAnnotationPresent(HostOverride.class)) continue;
            for (Class<?> c = modern.getClass(); c != null; c = c.getSuperclass()) {
                try {
                    called.add(c.getDeclaredMethod(m.getName(), m.getParameterTypes()));
                    break;
                } catch (NoSuchMethodException e) {
                    // further up
                }
            }
        }
        String who = block.getClass().getSuperclass().getSimpleName();
        EveryHookCallsSuper.ask("host of " + who, modern, called, modernThings);
        level.put(AT, state);
        IBlockState legacyState = block.getDefaultState();
        List<Object> legacyThings = List.of(WorldBridge1122.wrap(level), legacyState, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(AT), EnumFacing.UP,
                EntityBridge1122.wrap(player), new java.util.Random(1), Blocks.STONE,
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK));
        EveryHookCallsSuper.ask(who, block, EveryHookCallsSuper.of(block.getClass().getSuperclass()), legacyThings);
    }

    @Test
    void noHookComesBackToItself() throws ReflectiveOperationException {
        EveryHookCallsSuper.forget();
        everyHook(EveryHookCallsSuper.of(Block.class, Material.class, Material.WOOD));
        int reached = EveryHookCallsSuper.REACHED.size();
        for (Class<? extends Block> c : List.of(legacyconnector.v1_12_2.net.minecraft.block.BlockContainer.class, legacyconnector.v1_12_2.net.minecraft.block.BlockFence.class,
                legacyconnector.v1_12_2.net.minecraft.block.BlockSlab.class, legacyconnector.v1_12_2.net.minecraft.block.BlockDoor.class))
            everyHook(EveryHookCallsSuper.of(c, Material.class, Material.WOOD));
        for (Class<? extends Block> c : List.of(legacyconnector.v1_12_2.net.minecraft.block.BlockBush.class, legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves.class,
                legacyconnector.v1_12_2.net.minecraft.block.BlockTorch.class, legacyconnector.v1_12_2.net.minecraft.block.BlockFalling.class,
                legacyconnector.v1_12_2.net.minecraft.block.BlockLog.class, legacyconnector.v1_12_2.net.minecraft.block.BlockCrops.class,
                legacyconnector.v1_12_2.net.minecraft.block.BlockFire.class, legacyconnector.v1_12_2.net.minecraft.block.BlockSapling.class,
                legacyconnector.v1_12_2.net.minecraft.block.BlockGrass.class, legacyconnector.v1_12_2.net.minecraft.block.BlockOre.class))
            everyHook(EveryHookCallsSuper.of(c, null, null));
        assertEquals(Map.of(), EveryHookCallsSuper.LOOPS);
        assertTrue(reached >= 100, "hooks of Block reached: " + reached);
    }
}
