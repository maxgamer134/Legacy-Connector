package org.kylebeep.legacyconnector.mixinplugin.late.supers;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Clicks on the copper trapdoor with an old mod's mixin in its class; prints whether it is open after each. */
public final class MixedClicks {
    private static final BlockPos AT = new BlockPos(1, 64, 1);
    private static final BlockHitResult CLICK = new BlockHitResult(new Vec3(1.5, 64.5, 1.25), Direction.UP, AT, false);

    private MixedClicks() {}

    public static class Clicker extends Player {
        private Clicker() {
            super(null, null, 0, null);
        }

        @Override
        public ItemStack getItemInHand(InteractionHand hand) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    public static void run() throws Exception {
        GameForTests.boot();
        clicks("game", Blocks.COPPER_TRAPDOOR);
        // a block of a mod below the mixed class, with a super call of its own
        Object own = Allocated.of(Class.forName("testmod.OwnTrapdoor", true, MixedClicks.class.getClassLoader()));
        Allocated.set(own, TrapDoorBlock.class, "type", BlockSetType.COPPER);
        clicks("own", (Block) own);
        BlockState state = Blocks.COPPER_TRAPDOOR.defaultBlockState();
        System.out.println("HIT pick=" + Blocks.COPPER_TRAPDOOR.getCloneItemStack(BlocksLevel.of(Map.of(AT, state)), AT, state).getItem());
        var gravity = net.minecraft.world.entity.projectile.ThrowableProjectile.class.getDeclaredMethod("getDefaultGravity");
        gravity.setAccessible(true);
        System.out.println("HIT fall=" + (float) (double) gravity.invoke(Allocated.of(net.minecraft.world.entity.projectile.Snowball.class)));
        // called by the mod itself, from a method of another name
        BlocksLevel level = BlocksLevel.of(Map.of(AT, state)).writable();
        for (var m : Blocks.COPPER_TRAPDOOR.getClass().getDeclaredMethods()) {
            if (!m.getName().contains("testmod$press")) continue;
            m.setAccessible(true);
            m.invoke(Blocks.COPPER_TRAPDOOR, state, level, AT, Allocated.of(Clicker.class), InteractionHand.MAIN_HAND, CLICK);
            System.out.println("HIT press=" + level.getBlockState(AT).getValue(TrapDoorBlock.OPEN));
        }
    }

    private static void clicks(String name, Block block) throws Exception {
        BlocksLevel level = BlocksLevel.of(Map.of(AT, Blocks.COPPER_TRAPDOOR.defaultBlockState())).writable();
        var use = net.minecraft.world.level.block.state.BlockBehaviour.class.getDeclaredMethod("useItemOn", ItemStack.class, BlockState.class,
                net.minecraft.world.level.Level.class, BlockPos.class, Player.class, InteractionHand.class, BlockHitResult.class);
        use.setAccessible(true);
        for (int i = 1; i < 3; i++) {
            Object answer = use.invoke(block, ItemStack.EMPTY, level.getBlockState(AT), level, AT, Allocated.of(Clicker.class), InteractionHand.MAIN_HAND, CLICK);
            System.out.println("HIT " + name + i + "=" + answer + " " + level.getBlockState(AT).getValue(TrapDoorBlock.OPEN));
        }
    }
}
