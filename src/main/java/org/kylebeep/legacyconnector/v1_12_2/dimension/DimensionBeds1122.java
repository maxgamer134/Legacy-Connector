package org.kylebeep.legacyconnector.v1_12_2.dimension;

import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider.WorldSleepResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * Forge 1.12.2 asked a dimension's provider what a bed does there ({@code canSleepAt}: sleep, nothing, explode). A modern bed only knows the
 * dimension type's {@code bed_works} (from {@code canRespawnHere}), so in a mod's dimension the provider's answer is carried out where it differs.
 * A bed where players sleep but do not respawn also leaves the spawn point alone.
 */
public final class DimensionBeds1122 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Beds");

    enum Act { VANILLA, NOTHING, SLEEP, EXPLODE }

    static Act act(WorldSleepResult answer, boolean bedWorks) {
        if (answer == null) return Act.VANILLA;
        return switch (answer) {
            case ALLOW -> bedWorks ? Act.VANILLA : Act.SLEEP;
            case DENY -> Act.NOTHING;
            case BED_EXPLODES -> bedWorks ? Act.EXPLODE : Act.VANILLA;
        };
    }

    public static void register(net.neoforged.bus.api.IEventBus game) {
        game.addListener(EventPriority.LOWEST, DimensionBeds1122::onUse);
        game.addListener(DimensionBeds1122::onSetSpawn);
    }

    private static WorldProvider provider(Level level) {
        if (!(level instanceof ServerLevel server) || !Dimensions1122.ofAMod(server)) return null;
        return WorldBridge1122.wrap(server) instanceof World world ? World.mcc$get$provider(world) : null;
    }

    private static void onUse(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() != InteractionHand.MAIN_HAND || e.getUseBlock().isFalse() || !(e.getEntity() instanceof ServerPlayer player)) return;
        if (player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) return;
        Level level = e.getLevel();
        BlockState state = level.getBlockState(e.getPos());
        // a legacy mod's own bed runs its own code, which asks the provider itself
        if (!(state.getBlock() instanceof BedBlock bed) || state.getBlock() instanceof org.kylebeep.legacyconnector.core.HostedBeds.Host) return;
        var head = state.getValue(BedBlock.PART) == BedPart.HEAD ? e.getPos() : e.getPos().relative(state.getValue(BedBlock.FACING));
        BlockState headState = level.getBlockState(head);
        if (!headState.is(bed)) return;
        Act act;
        try {
            WorldProvider provider = provider(level);
            if (provider == null || !(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer legacy)) return;
            act = act(provider.canSleepAt(legacy, BlockPos.mcc$of(head)), level.dimensionType().bedWorks());
        } catch (RuntimeException | LinkageError failed) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 WorldProvider.canSleepAt", null, failed);
            return;
        }
        LOG.info("Bed used at {}: the provider's answer is carried out as {}", head, act);
        if (act == Act.VANILLA) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        if (act == Act.SLEEP) {
            if (headState.getValue(BedBlock.OCCUPIED)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("block.minecraft.bed.occupied"), true);
                return;
            }
            player.startSleepInBed(head).ifLeft(problem -> {
                LOG.info("Cannot sleep in the bed at {}: {}", head, problem);
                if (problem.getMessage() != null) player.displayClientMessage(problem.getMessage(), true);
            });
        } else if (act == Act.EXPLODE) {
            level.removeBlock(head, false);
            var foot = head.relative(headState.getValue(BedBlock.FACING).getOpposite());
            if (level.getBlockState(foot).is(bed)) level.removeBlock(foot, false);
            var centre = head.getCenter();
            level.explode(null, level.damageSources().badRespawnPointExplosion(centre), null, centre, 5.0F, true, Level.ExplosionInteraction.BLOCK);
        }
    }

    /** 1.12.2 kept a spawn point per dimension: sleeping where nobody respawns does not replace the one players have. */
    private static void onSetSpawn(PlayerSetSpawnEvent e) {
        if (e.isForced() || e.getNewSpawn() == null || e.getEntity().getServer() == null) return;
        try {
            // the game's own three keep today's points: a respawn anchor works in the Nether, which no old provider let anyone respawn in
            if (Dimensions1122.idOf(e.getSpawnLevel().location()) == null) return;
            WorldProvider provider = provider(e.getEntity().getServer().getLevel(e.getSpawnLevel()));
            if (provider != null && !provider.canRespawnHere()) e.setCanceled(true);
        } catch (RuntimeException | LinkageError failed) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 WorldProvider.canRespawnHere", null, failed);
        }
    }

    private DimensionBeds1122() {
    }
}
