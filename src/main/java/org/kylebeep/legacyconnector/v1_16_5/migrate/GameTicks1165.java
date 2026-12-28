package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ConduitBlockEntity;
import net.minecraft.world.level.block.entity.EnchantingTableBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The ticks the game's own block entities had up to 1.16. Read in 1.14.4, 1.15.2 and 1.16.5: the furnaces, hopper, brewing stand, campfire, chests, spawner and
 * the others below were {@code TickableBlockEntity} themselves, so a mod's subclass (a furnace of its own type) was ticked without a line of its own. Since 1.17
 * the game's block hands out the ticker, and only for the game's own block entity type: a mod's type got none, and its furnace never burned.
 *
 * <p>Not here: the skull (its tick moves a dragon head's jaw and asks for the game's dragon head block) and the daylight detector (its tick asks for
 * the game's detector block; the 1.17 one is private).
 */
public final class GameTicks1165 {
    private GameTicks1165() {}

    private static final BlockEntityTicker<BlockEntity> TICKER = (level, pos, state, be) -> run(level, pos, state, be);

    /** The ticker of what the game's class did in its own 1.16 tick on this side; null for a class that did nothing there. */
    static BlockEntityTicker<BlockEntity> ticker(BlockEntity be, boolean clientSide) {
        return ticks(be, clientSide) ? TICKER : null;
    }

    /** Whether the game's class below the block entity did something in its tick on this side. */
    static boolean ticks(BlockEntity be, boolean clientSide) {
        if (be instanceof CampfireBlockEntity || be instanceof BeaconBlockEntity || be instanceof BellBlockEntity || be instanceof ConduitBlockEntity
                || be instanceof ShulkerBoxBlockEntity || be instanceof SpawnerBlockEntity || be instanceof TheEndGatewayBlockEntity) return true;
        if (clientSide) return be instanceof ChestBlockEntity || be instanceof EnderChestBlockEntity || be instanceof EnchantingTableBlockEntity;
        return be instanceof AbstractFurnaceBlockEntity || be instanceof HopperBlockEntity || be instanceof BrewingStandBlockEntity || be instanceof BeehiveBlockEntity;
    }

    /** {@code be.tick()} called from outside: the block entity's own {@code tick()} override, else the game's. */
    public static void tick(BlockEntity be) {
        if (be instanceof TickableBlockEntity1165 own) own.tick();
        else tickDefault(be);
    }

    /** The game's own 1.16 {@code tick()} (a subclass's {@code super.tick()}). */
    public static void tickDefault(BlockEntity be) {
        Level level = be.getLevel();
        if (level != null) run(level, be.getBlockPos(), be.getBlockState(), be);
    }

    private static void run(Level level, BlockPos pos, BlockState state, BlockEntity be) {
        boolean client = level.isClientSide();
        if (!ticks(be, client)) return;
        switch (be) {
            case AbstractFurnaceBlockEntity furnace -> AbstractFurnaceBlockEntity.serverTick(level, pos, state, furnace);
            case HopperBlockEntity hopper -> HopperBlockEntity.pushItemsTick(level, pos, state, hopper);
            case BrewingStandBlockEntity stand -> BrewingStandBlockEntity.serverTick(level, pos, state, stand);
            case BeehiveBlockEntity hive -> BeehiveBlockEntity.serverTick(level, pos, state, hive);
            case ChestBlockEntity chest -> ChestBlockEntity.lidAnimateTick(level, pos, state, chest);
            case EnderChestBlockEntity chest -> EnderChestBlockEntity.lidAnimateTick(level, pos, state, chest);
            case EnchantingTableBlockEntity table -> EnchantingTableBlockEntity.bookAnimationTick(level, pos, state, table);
            case CampfireBlockEntity fire -> {
                // 1.16 read the block's own LIT: a mod's fire block without the property has nothing to read
                boolean lit = state.hasProperty(CampfireBlock.LIT) && state.getValue(CampfireBlock.LIT);
                if (client) {
                    if (lit) CampfireBlockEntity.particleTick(level, pos, state, fire);
                } else if (lit) CampfireBlockEntity.cookTick(level, pos, state, fire);
                else CampfireBlockEntity.cooldownTick(level, pos, state, fire);
            }
            case BeaconBlockEntity beacon -> BeaconBlockEntity.tick(level, pos, state, beacon);
            case BellBlockEntity bell -> {
                if (client) BellBlockEntity.clientTick(level, pos, state, bell);
                else BellBlockEntity.serverTick(level, pos, state, bell);
            }
            case ConduitBlockEntity conduit -> {
                if (client) ConduitBlockEntity.clientTick(level, pos, state, conduit);
                else ConduitBlockEntity.serverTick(level, pos, state, conduit);
            }
            case ShulkerBoxBlockEntity box -> ShulkerBoxBlockEntity.tick(level, pos, state, box);
            case SpawnerBlockEntity spawner -> {
                if (client) SpawnerBlockEntity.clientTick(level, pos, state, spawner);
                else SpawnerBlockEntity.serverTick(level, pos, state, spawner);
            }
            case TheEndGatewayBlockEntity gateway -> {
                if (client) TheEndGatewayBlockEntity.beamAnimationTick(level, pos, state, gateway);
                else TheEndGatewayBlockEntity.portalTick(level, pos, state, gateway);
            }
            default -> { }
        }
    }
}
