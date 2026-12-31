package org.kylebeep.legacyconnector.core;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;

/**
 * Forge up to 1.12.2 kept one spawn point per dimension (EntityPlayer.spawnChunkMap and spawnForcedMap) and read the one of the dimension a player was
 * made anew in; the game keeps one in all, so a point set in a mod's dimension took the bed at home away. The game's own stays the overworld's (and that
 * of modern mods' dimensions); those of the old mods' dimensions, the Nether and the End lie in the part of the player's data that survives death.
 */
public final class SpawnPoints {
    private static final String KEY = "legacyconnector:spawn_points";
    /** Which dimensions are an old mod's, asked of each old version that runs. */
    private static final List<Predicate<ResourceLocation>> OLD = new CopyOnWriteArrayList<>();
    private static boolean listening;

    public record Point(BlockPos pos, boolean forced) {}

    private SpawnPoints() {}

    public static synchronized void register(IEventBus game, Predicate<ResourceLocation> old) {
        OLD.add(old);
        if (listening) return;
        listening = true;
        listen(game);
    }

    static void listen(IEventBus game) {
        game.addListener(EventPriority.LOWEST, SpawnPoints::onSet);
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) keepSaved(player);
        });
    }

    static void old(Predicate<ResourceLocation> old) {
        OLD.add(old);
    }

    private static boolean oldMods(ResourceKey<Level> dimension) {
        for (var old : OLD) if (old.test(dimension.location())) return true;
        return false;
    }

    /** Whether the points of that dimension lie here. */
    static boolean apart(ResourceKey<Level> dimension) {
        return Level.NETHER.equals(dimension) || Level.END.equals(dimension) || oldMods(dimension);
    }

    /** A bed slept in in an old mod's dimension: that dimension's point, the game's own stays. Asked last, so every other listener has heard of it. */
    static void onSet(PlayerSetSpawnEvent e) {
        if (e.getNewSpawn() == null || !oldMods(e.getSpawnLevel()) || !(e.getEntity() instanceof ServerPlayer player)) return;
        Point before = get(player.getPersistentData(), e.getSpawnLevel());
        put(player.getPersistentData(), e.getSpawnLevel(), e.getNewSpawn(), e.isForced());
        e.setCanceled(true);
        // the game's own line for a bed, which it says after the event
        if (!e.isForced() && asking != player && (before == null || !before.pos().equals(e.getNewSpawn()))) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("block.minecraft.set_spawn"));
        }
    }

    /** The player a mod sets a point for, without a bed. */
    private static ServerPlayer asking;

    /**
     * Asks the handlers of a spawn point about one a mod sets where the player is; true when one refuses. Not asked here where the game's own setter
     * does so.
     */
    public static boolean refused(ServerPlayer player, BlockPos pos, boolean forced) {
        var dimension = player.level().dimension();
        if (!apart(dimension) && (pos != null || holds(player, dimension))) return false;
        asking = player;
        try {
            return net.neoforged.neoforge.event.EventHooks.onPlayerSpawnSet(player, dimension, pos, forced);
        } finally {
            asking = null;
        }
    }

    /** Sends the player elsewhere than the game found: the charge its respawn anchor lost for that comes back. */
    static void send(PlayerRespawnPositionEvent e, DimensionTransition to) {
        var found = e.getOriginalDimensionTransition();
        boolean was = e.getDimensionTransition() == found, is = to == found;
        e.setDimensionTransition(to);
        if (was != is) charge(e, found, is ? -1 : 1);
    }

    private static void charge(PlayerRespawnPositionEvent e, DimensionTransition found, int by) {
        // ServerPlayer.findRespawnAndUseSpawnBlock: no charge is taken for a forced point, after the End, or when there is no room
        if (e.isFromEndFight() || found.missingRespawnBlock() || !(e.getEntity() instanceof ServerPlayer player) || player.isRespawnForced()) return;
        var pos = player.getRespawnPosition();
        var level = found.newLevel();
        if (pos == null || !level.dimension().equals(player.getRespawnDimension())) return;
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.RespawnAnchorBlock)) return;
        var charge = net.minecraft.world.level.block.RespawnAnchorBlock.CHARGE;
        int now = state.getValue(charge) + by;
        if (charge.getPossibleValues().contains(now)) level.setBlock(pos, state.setValue(charge, now), 3);
    }

    /** Sets the point of that dimension; a null position removes it. */
    static void put(CompoundTag data, ResourceKey<Level> dimension, BlockPos pos, boolean forced) {
        CompoundTag kept = data.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag points = kept.getCompound(KEY);
        String key = dimension.location().toString();
        if (pos == null) {
            if (!points.contains(key)) return;
            points.remove(key);
        } else {
            CompoundTag point = new CompoundTag();
            point.putInt("x", pos.getX());
            point.putInt("y", pos.getY());
            point.putInt("z", pos.getZ());
            point.putBoolean("forced", forced);
            points.put(key, point);
        }
        kept.put(KEY, points);
        data.put(Player.PERSISTED_NBT_TAG, kept);
    }

    /** The point kept here for that dimension, or null. */
    static Point get(CompoundTag data, ResourceKey<Level> dimension) {
        CompoundTag points = data.getCompound(Player.PERSISTED_NBT_TAG).getCompound(KEY);
        String key = dimension.location().toString();
        if (!points.contains(key)) return null;
        CompoundTag point = points.getCompound(key);
        return new Point(new BlockPos(point.getInt("x"), point.getInt("y"), point.getInt("z")), point.getBoolean("forced"));
    }

    /** The one point of a world saved before the points were kept apart: from now on the point of the dimension it was set in. */
    static void keepSaved(ServerPlayer player) {
        var dimension = player.getRespawnDimension();
        if (player.getRespawnPosition() == null || dimension == null || !oldMods(dimension)) return;
        if (get(player.getPersistentData(), dimension) == null) {
            put(player.getPersistentData(), dimension, player.getRespawnPosition(), player.isRespawnForced());
        }
        letGo(player);
    }

    /** The player whose point is only moved, not taken away. */
    private static ServerPlayer moving;

    /** Whether the event under way comes from moving a point: nothing a mod is told of. */
    public static boolean moves(PlayerSetSpawnEvent e) {
        return moving != null && e.getEntity() == moving;
    }

    private static void letGo(ServerPlayer player) {
        moving = player;
        try {
            player.setRespawnPosition(Level.OVERWORLD, null, 0.0F, false, false);
        } finally {
            moving = null;
        }
    }

    private static boolean holds(ServerPlayer player, ResourceKey<Level> dimension) {
        return player.getRespawnPosition() != null && dimension.equals(player.getRespawnDimension());
    }

    /** The player's point of that dimension, or null. */
    public static Point of(ServerPlayer player, ResourceKey<Level> dimension) {
        Point kept = get(player.getPersistentData(), dimension);
        if (kept != null) return kept;
        return holds(player, dimension) ? new Point(player.getRespawnPosition(), player.isRespawnForced()) : null;
    }

    /** The dimensions the player has a point in. */
    public static Set<ResourceKey<Level>> dimensions(ServerPlayer player) {
        Set<ResourceKey<Level>> out = new LinkedHashSet<>();
        if (player.getRespawnPosition() != null && player.getRespawnDimension() != null) out.add(player.getRespawnDimension());
        for (String key : player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(KEY).getAllKeys()) {
            ResourceLocation location = ResourceLocation.tryParse(key);
            if (location != null) out.add(ResourceKey.create(Registries.DIMENSION, location));
        }
        return out;
    }

    /** The point of the dimension an old version knows by that number, or null. */
    public static Point of(ServerPlayer player, int dimension, ToIntFunction<ResourceKey<Level>> numbers) {
        for (var key : dimensions(player)) if (numbers.applyAsInt(key) == dimension) return of(player, key);
        return null;
    }

    /** {@code EntityPlayer.setSpawnChunk}: the point of that dimension alone; a null position takes it away. */
    public static void set(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos, boolean forced) {
        if (apart(dimension)) {
            put(player.getPersistentData(), dimension, pos, forced);
            // an earlier version of the layer put it into the game's one point
            if (holds(player, dimension)) letGo(player);
        } else if (pos != null) {
            var before = player.getRespawnDimension();
            if (player.getRespawnPosition() != null && before != null && oldMods(before) && get(player.getPersistentData(), before) == null) {
                put(player.getPersistentData(), before, player.getRespawnPosition(), player.isRespawnForced());
            }
            player.setRespawnPosition(dimension, pos, 0.0F, forced, false);
        } else if (holds(player, dimension)) {
            player.setRespawnPosition(Level.OVERWORLD, null, 0.0F, false, false);
        }
    }

    /**
     * Puts a player who is made anew in that dimension at the point kept for it, or, when the bed is gone, where the dimension's {@code world} rule says.
     * False when no point is kept there.
     */
    public static boolean place(PlayerRespawnPositionEvent e, ServerLevel level, BiFunction<ServerLevel, ServerPlayer, BlockPos> world) {
        if (!(e.getEntity() instanceof ServerPlayer player)) return false;
        Point kept = get(player.getPersistentData(), level.dimension());
        if (kept == null) return false;
        Vec3 spot = spot(level, kept);
        boolean missing = spot == null;
        if (missing) {
            BlockPos free = world.apply(level, player);
            if (free == null) free = ground(level, level.getSharedSpawnPos());
            if (free == null) free = player.adjustSpawnLocation(level, level.getSharedSpawnPos());
            spot = Vec3.atBottomCenterOf(free);
        }
        send(e, new DimensionTransition(level, spot, Vec3.ZERO, level.getSharedSpawnAngle(), 0.0F, missing,
                e.getOriginalDimensionTransition().postDimensionTransition()));
        // the overworld's point was not asked
        e.setCopyOriginalSpawnPosition(true);
        return true;
    }

    /**
     * Makes the player anew in that dimension: at the point kept for it, else at its spawn place. A point of another dimension is neither used nor
     * taken away.
     */
    public static void bringTo(PlayerRespawnPositionEvent e, ServerLevel level, BiFunction<ServerLevel, ServerPlayer, BlockPos> world) {
        if (!(e.getEntity() instanceof ServerPlayer player) || place(e, level, world)) return;
        var game = e.getOriginalDimensionTransition();
        // the overworld: the game asked its point itself
        if (level == game.newLevel()) return;
        BlockPos free = world.apply(level, player);
        if (free == null) free = ground(level, level.getSharedSpawnPos());
        if (free == null) return;
        send(e, new DimensionTransition(level, Vec3.atBottomCenterOf(free), Vec3.ZERO, level.getSharedSpawnAngle(), 0.0F, false,
                game.postDimensionTransition()));
        e.setCopyOriginalSpawnPosition(true);
    }

    /** The nearest place a player can stand at, in that column or one up to 16 blocks away; null where there is no ground, as in a void world. */
    static BlockPos ground(ServerLevel level, BlockPos near) {
        for (int ring = 0; ring <= 16; ring += 4) {
            for (int x = -ring; x <= ring; x += 4) {
                for (int z = -ring; z <= ring; z += 4) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != ring) continue;
                    BlockPos found = column(level, near.offset(x, 0, z));
                    if (found != null) return found;
                }
            }
        }
        return null;
    }

    private static BlockPos column(ServerLevel level, BlockPos at) {
        int low = level.getMinBuildHeight() + 1, high = level.getMaxBuildHeight() - 2;
        int from = Math.max(low, Math.min(high, at.getY()));
        for (int y = from; y <= high; y++) if (stands(level, at.atY(y))) return at.atY(y);
        for (int y = from - 1; y >= low; y--) if (stands(level, at.atY(y))) return at.atY(y);
        return null;
    }

    /** Two free, dry blocks over a solid one or over water. */
    private static boolean stands(ServerLevel level, BlockPos pos) {
        if (!empty(level, pos) || !empty(level, pos.above())) return false;
        var below = level.getBlockState(pos.below());
        return !below.getCollisionShape(level, pos.below()).isEmpty() || below.getFluidState().getType().isSame(net.minecraft.world.level.material.Fluids.WATER);
    }

    private static boolean empty(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }

    /** {@code EntityPlayer.getBedSpawnLocation}: beside the bed, or at a forced point with room for a player; null else. */
    static Vec3 spot(ServerLevel level, Point point) {
        var pos = point.pos();
        var state = level.getBlockState(pos);
        if (state.getBlock() instanceof BedBlock) {
            return BedBlock.findStandUpPosition(EntityType.PLAYER, level, pos, state.getValue(BedBlock.FACING), 0.0F).orElse(null);
        }
        var bed = state.getRespawnPosition(EntityType.PLAYER, level, pos, 0.0F);
        if (bed.isPresent()) return bed.get().position();
        if (!point.forced()) return null;
        var above = level.getBlockState(pos.above());
        return state.getBlock().isPossibleToRespawnInThis(state) && above.getBlock().isPossibleToRespawnInThis(above)
                ? new Vec3(pos.getX() + 0.5D, pos.getY() + 0.1D, pos.getZ() + 0.5D) : null;
    }
}
