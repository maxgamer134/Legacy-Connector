package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityWither;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/**
 * Which blocks a dragon or wither of 1.7.10 takes away ({@code Block.canEntityDestroy}, which asked for the entity's class, so a mod's subclass counts): all but the
 * ones named there. Of the blocks that came after 1.7.10 today's lists say which a boss leaves (barriers, gateways, reinforced deepslate).
 */
public final class BossBlocks1710 {
    private static final Set<Block> WITHER_LEAVES = Set.of(Blocks.BEDROCK, Blocks.END_PORTAL, Blocks.END_PORTAL_FRAME, Blocks.COMMAND_BLOCK);
    private static final Set<Block> DRAGON_LEAVES = Set.of(Blocks.OBSIDIAN, Blocks.END_STONE, Blocks.BEDROCK);
    /** Blocks of 1.7.10 that only today's lists keep from one of them. */
    private static final Set<Block> TAKEN_THEN = Set.of(Blocks.IRON_BARS, Blocks.END_PORTAL, Blocks.END_PORTAL_FRAME, Blocks.COMMAND_BLOCK, Blocks.MOVING_PISTON);

    private BossBlocks1710() {}

    public static boolean takes(Entity boss, legacyconnector.v1_7_10.net.minecraft.block.Block block, IBlockAccess world, int x, int y, int z) {
        boolean wither = boss instanceof EntityWither;
        if (!wither && !(boss instanceof EntityDragon)) return true;
        BlockState there = null;
        try {
            if (world != null) there = world.mcc$modernState(x, y, z);
        } catch (RuntimeException e) {
            // a world that only old code knows
        }
        if (there == null || there.isAir()) there = BlockBridge.toModern(block, 0);
        if ((wither ? WITHER_LEAVES : DRAGON_LEAVES).contains(there.getBlock())) return false;
        return TAKEN_THEN.contains(there.getBlock()) || !there.is(wither ? BlockTags.WITHER_IMMUNE : BlockTags.DRAGON_IMMUNE);
    }
}
