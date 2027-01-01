package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Members of 1.14's and 1.15's levels and players that a mod's class around another level or player passes on, and later versions dropped or reshaped. */
public final class Wrappers1152 {
    private Wrappers1152() {}

    // ---- levels

    public static void addAllPendingBlockEntities(Level level, Collection<BlockEntity> added) {
        for (BlockEntity be : List.copyOf(added)) level.setBlockEntity(be);
    }

    /** MCP {@code findBlockstateInArea}: the first such block the box touches, or null. */
    public static BlockState containsBlock(Level level, AABB box, Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(net.minecraft.util.Mth.floor(box.minX), net.minecraft.util.Mth.floor(box.minY), net.minecraft.util.Mth.floor(box.minZ),
                net.minecraft.util.Mth.ceil(box.maxX) - 1, net.minecraft.util.Mth.ceil(box.maxY) - 1, net.minecraft.util.Mth.ceil(box.maxZ) - 1)) {
            BlockState state = level.getBlockState(pos);
            if (state.is(block)) return state;
        }
        return null;
    }

    /** Puts out the fire in front of the side a player hit. */
    public static boolean extinguishFire(Level level, Player player, BlockPos pos, Direction side) {
        BlockPos fire = pos.relative(side);
        if (!(level.getBlockState(fire).getBlock() instanceof BaseFireBlock)) return false;
        level.levelEvent(player, LevelEvent.SOUND_EXTINGUISH_FIRE, fire, 0);
        level.removeBlock(fire, false);
        return true;
    }

    /** Forge's {@code getBiomeBody}, what {@code getBiome} did when the dimension did not answer itself. */
    public static Biome getBiomeBody(Level level, BlockPos pos) {
        return level.getBiome(pos).value();
    }

    public static Vec3 getFogColor(Level level, float partialTicks) {
        return Dims1152.dimension(level).getFogColor(level.getTimeOfDay(partialTicks), partialTicks);
    }

    /** MCP {@code setInitialSpawnLocation}. */
    public static void validateSpawn(Level level) {
        if (level instanceof ServerLevel server) server.setDefaultSpawnPos(new BlockPos(8, 64, 8), 0.0F);
    }

    /** How far a chunk must be for its blocks to be collided with: a level takes loaded chunks, another reader any. */
    public static ChunkStatus statusForCollisions(LevelReader level) {
        return level instanceof Level ? ChunkStatus.FULL : ChunkStatus.EMPTY;
    }

    /** The field {@code level.levelData}, read by a subclass. */
    public static net.minecraft.world.level.storage.LevelData levelData(Level level) {
        return level.getLevelData();
    }

    /** Forge's {@code initCapabilities()}, in the constructor of its server level: attachments need no such step. */
    public static void initCapabilities(ServerLevel level) {}

    // ---- players

    public static BlockPos spawnOf(Level level) {
        return level.getSharedSpawnPos();
    }

    public static float spawnAngle() {
        return 0.0F;
    }

    /** {@code player.drop(all)}: the item entity of what the player held (1.16: only whether something was dropped). */
    public static ItemEntity drop(Player player, boolean all) {
        ItemStack held = player.getInventory().getSelected();
        return player.drop(player.getInventory().removeItem(player.getInventory().selected, all && !held.isEmpty() ? held.getCount() : 1), false, true);
    }

    /** MCP {@code dismountEntity(vehicle)}: next to what the entity rode. */
    public static void findStandUpPosition(LivingEntity entity, Entity vehicle) {
        Vec3 place = vehicle.getDismountLocationForPassenger(entity);
        entity.teleportTo(place.x, place.y, place.z);
    }

    /** MCP {@code getCollisionBoundingBox()}: the box others bump into, or null. */
    public static AABB getCollideBox(Entity entity) {
        return entity.canBeCollidedWith() ? entity.getBoundingBox() : null;
    }

    public static boolean isSpawnForced(Player player, LegacyDimensionType1152 type) {
        return player instanceof ServerPlayer server && server.isRespawnForced() && server.getRespawnDimension() == Dims1152.key(type);
    }

    public static void setSpawnDimenion(Player player, LegacyDimensionType1152 type) {
        if (player instanceof ServerPlayer server && server.getRespawnPosition() != null) {
            server.setRespawnPosition(Dims1152.key(type), server.getRespawnPosition(), server.getRespawnAngle(), server.isRespawnForced(), false);
        }
    }

    /** 1.20 gave signs a back. */
    public static void openTextEdit(Player player, SignBlockEntity sign) {
        player.openTextEdit(sign, true);
    }

    public static void sendRemoveEntity(ServerPlayer player, Entity entity) {
        player.connection.send(new ClientboundRemoveEntitiesPacket(entity.getId()));
    }

    /** It took an entity back from a list of removals still to be sent; {@link #sendRemoveEntity} sends at once. */
    public static void cancelRemoveEntity(ServerPlayer player, Entity entity) {}

    /** {@code doCheckFallDamage(y, onGround)}, without the sideways movement. */
    public static void doCheckFallDamage(ServerPlayer player, double y, boolean onGround) {
        player.doCheckFallDamage(0.0D, y, 0.0D, onGround);
    }

    public static void initMenu(ServerPlayer player) {
        player.initMenu(player.containerMenu);
    }

    public static void sendTexturePack(ServerPlayer player, String url, String hash) {
        player.connection.send(new ClientboundResourcePackPushPacket(UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8)), url, hash, false, Optional.empty()));
    }

    public static void trackChunk(ServerPlayer player, ChunkPos pos, Packet<?> chunk, Packet<?> light) {
        player.connection.send(light);
        player.connection.send(chunk);
    }

    public static void updateOptions(ServerPlayer player, ServerboundClientInformationPacket packet) {
        player.updateOptions(packet.information());
    }

    /**
     * 1.15's and 1.16's {@code player.drop(all)}, which {@code Player} lacks now: whether the held stack (or one of it) was dropped. The server's player has it
     * still, and the player at the screen asks the server; any other (a mod's fake player) does what the old body did: an item may refuse, and the toss is told.
     */
    public static boolean dropSelected(Player player, boolean all) {
        if (player instanceof net.minecraft.server.level.ServerPlayer server) return server.drop(all);
        if (player.level().isClientSide && Screen.own(player)) return Screen.drop(player, all);
        ItemStack held = player.getInventory().getSelected();
        if (held.isEmpty() || !held.onDroppedByPlayer(player)) return false;
        ItemStack taken = player.getInventory().removeItem(player.getInventory().selected, all ? held.getCount() : 1);
        return net.neoforged.neoforge.common.CommonHooks.onPlayerTossEvent(player, taken, true) != null;
    }

    /** Loaded in a client only. */
    private static final class Screen {
        static boolean own(Player player) {
            return player instanceof net.minecraft.client.player.LocalPlayer;
        }

        static boolean drop(Player player, boolean all) {
            return ((net.minecraft.client.player.LocalPlayer) player).drop(all);
        }
    }
}
