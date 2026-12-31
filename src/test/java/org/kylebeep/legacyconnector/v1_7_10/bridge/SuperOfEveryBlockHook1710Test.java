package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.adapter.HostOverride;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore;
import testmod1122.EveryHookCallsSuper;

/** The 1.7.10 side of the 1.12.2 test of the same name: Forge 1.7.10's Block.getFlammability is {@code Blocks.fire.getFlammability(this)} too. */
class SuperOfEveryBlockHook1710Test {
    private static final BlockPos AT = new BlockPos(8, 70, 8);
    private static int count;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        for (var r : List.of(net.minecraft.core.registries.BuiltInRegistries.BLOCK, net.minecraft.core.registries.BuiltInRegistries.ITEM))
            ((net.minecraft.core.MappedRegistry<?>) r).unfreeze();
    }

    private static net.minecraft.world.level.block.Block registered(Block block) {
        String name = "callssuper" + count++;
        block.setBlockName(name);
        BlockBridge.register(block, null, name, "callssuper", new Object[0]);
        return BlockBridge.modernBlock(block);
    }

    public static class Burning extends Block {
        public Burning() {
            super(Material.wood);
        }

        @Override
        public int getFlammability(IBlockAccess world, int x, int y, int z, ForgeDirection face) {
            return super.getFlammability(world, x, y, z, face) + 1;
        }

        @Override
        public int getFireSpreadSpeed(IBlockAccess world, int x, int y, int z, ForgeDirection face) {
            return super.getFireSpreadSpeed(world, x, y, z, face) + 2;
        }
    }

    @Test
    void theFireTableAnswersTheSuperCall() throws ReflectiveOperationException {
        var block = new Burning();
        var state = registered(block).defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withServer();
        assertEquals(1, state.getFlammability(level, AT, Direction.UP));
        assertEquals(2, state.getFireSpreadSpeed(level, AT, Direction.UP));
        Blocks.fire.setFireInfo(block, 30, 60);
        assertEquals(61, state.getFlammability(level, AT, Direction.UP));
        assertEquals(32, state.getFireSpreadSpeed(level, AT, Direction.UP));
    }

    private static void everyHook(Block block) throws ReflectiveOperationException {
        var modern = registered(block);
        var state = modern.defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withServer().withWorldData().writable();
        var player = AServerPlayer.source(level);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(AT), Direction.UP, AT, false);
        List<Object> modernThings = List.of(level, state, AT, Direction.UP, player, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK), hit,
                net.minecraft.util.RandomSource.create(1), net.minecraft.world.phys.shapes.CollisionContext.empty(), net.minecraft.world.level.block.Blocks.STONE);
        List<Method> called = new ArrayList<>();
        for (Method m : LegacyBlockCore.class.getDeclaredMethods()) {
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
        List<Object> legacyThings = List.of(World.mcc$wrap(level), ForgeDirection.UP, EntityBridge.wrap(player), new java.util.Random(1), Blocks.stone,
                new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.stick));
        EveryHookCallsSuper.ask(who, block, EveryHookCallsSuper.of(block.getClass().getSuperclass()), legacyThings);
    }

    @Test
    void noHookComesBackToItself() throws ReflectiveOperationException {
        EveryHookCallsSuper.forget();
        everyHook(EveryHookCallsSuper.of(Block.class, Material.class, Material.wood));
        int reached = EveryHookCallsSuper.REACHED.size();
        for (Class<? extends Block> c : List.of(legacyconnector.v1_7_10.net.minecraft.block.BlockContainer.class, legacyconnector.v1_7_10.net.minecraft.block.BlockFence.class,
                legacyconnector.v1_7_10.net.minecraft.block.BlockSlab.class, legacyconnector.v1_7_10.net.minecraft.block.BlockDoor.class))
            everyHook(EveryHookCallsSuper.of(c, Material.class, Material.wood));
        for (Class<? extends Block> c : List.of(legacyconnector.v1_7_10.net.minecraft.block.BlockBush.class, legacyconnector.v1_7_10.net.minecraft.block.BlockLeaves.class,
                legacyconnector.v1_7_10.net.minecraft.block.BlockTorch.class, legacyconnector.v1_7_10.net.minecraft.block.BlockFalling.class,
                legacyconnector.v1_7_10.net.minecraft.block.BlockLog.class, legacyconnector.v1_7_10.net.minecraft.block.BlockCrops.class,
                legacyconnector.v1_7_10.net.minecraft.block.BlockFire.class, legacyconnector.v1_7_10.net.minecraft.block.BlockSapling.class,
                legacyconnector.v1_7_10.net.minecraft.block.BlockGrass.class, legacyconnector.v1_7_10.net.minecraft.block.BlockOre.class))
            everyHook(EveryHookCallsSuper.of(c, null, null));
        assertEquals(Map.of(), EveryHookCallsSuper.LOOPS);
        assertTrue(reached >= 100, "hooks of Block reached: " + reached);
    }
}
