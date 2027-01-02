package org.kylebeep.legacyconnector.core.drive;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ServerboundPaddleBoatPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import org.kylebeep.legacyconnector.core.TestChunks;

/** The driver's area (a stone floor high above the ground, far out) and its player, with the few things a step does with them. */
final class DriveStage {
    static final int SPACING = 12;
    /** Width of a place's floor. */
    static final int SIZE = 9;
    static final int X = 30000, Y = 200, Z = 30000;
    static final int SIDE = 6;

    final MinecraftServer server;
    final ServerLevel level;
    final int places;
    DrivePlayer player;
    DriveScripts scripts;
    private DriveReport report;
    private boolean mobSpawning;
    private final List<ChunkPos> held = new ArrayList<>();
    private String current = "";

    DriveStage(MinecraftServer server, int places) {
        this.server = server;
        this.level = server.overworld();
        this.places = places;
    }

    /** The corner of a place's floor, one above it: where its subject stands is {@link #middle}. */
    BlockPos corner(int place) {
        return new BlockPos(X + place % SIDE * SPACING, Y, Z + place / SIDE * SPACING);
    }

    /** Where features generate: in the middle under the floors, with room above. */
    BlockPos garden() {
        return new BlockPos(X + SIDE * SPACING / 2, Y - 80, Z + SIDE * SPACING / 2);
    }

    void fill(BlockPos from, BlockPos to, net.minecraft.world.level.block.state.BlockState state) {
        for (BlockPos at : BlockPos.betweenClosed(from, to)) {
            level.setBlock(at, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
        }
    }

    /** Takes away the garden's patch and whatever grew from it. */
    void emptyGarden() {
        BlockPos middle = garden();
        for (BlockPos at : BlockPos.betweenClosed(middle.offset(-16, -6, -16), middle.offset(16, 48, 16))) {
            if (!level.getBlockState(at).isAir()) {
                level.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
    }

    BlockPos middle(int place) {
        return corner(place).offset(4, 0, 4);
    }

    void load() {
        for (int x = (X >> 4) - 1; x <= (X + SIDE * SPACING >> 4) + 1; x++) {
            for (int z = (Z >> 4) - 1; z <= (Z + SIDE * SPACING >> 4) + 1; z++) {
                ChunkPos at = new ChunkPos(x, z);
                if (TestChunks.hold(level, at)) held.add(at);
            }
        }
    }

    boolean loaded() {
        for (int i = 0; i < places; i++) {
            if (!level.isPositionEntityTicking(corner(i)) || !level.isPositionEntityTicking(corner(i).offset(SIZE, 0, SIZE))) return false;
        }
        return true;
    }

    /** For the failure line: the chunks under the places that are not entity ticking, with what the chunk map knows of the first ones. */
    String missing() {
        Set<ChunkPos> missing = new LinkedHashSet<>();
        for (int i = 0; i < places; i++) {
            for (BlockPos at : List.of(corner(i), corner(i).offset(SIZE, 0, SIZE))) {
                if (!level.isPositionEntityTicking(at)) missing.add(new ChunkPos(at));
            }
        }
        StringBuilder out = new StringBuilder(missing.size() + " chunks not entity ticking, " + level.getChunkSource().getLoadedChunksCount()
                + " loaded in the level");
        missing.stream().limit(6).forEach(c -> out.append("; ").append(c).append(level.hasChunk(c.x, c.z) ? " full" : " not full")
                .append(" [").append(level.getChunkSource().getChunkDebugData(c).strip().replaceAll("\\s+", " ")).append(']'));
        return out.toString();
    }

    void open(DriveReport report) {
        this.report = report;
        mobSpawning = level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        enter();
    }

    private void enter() {
        player = new DrivePlayer(server, level);
        Vec3 at = Vec3.atBottomCenterOf(corner(0).offset(1, 0, 1));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        level.addNewPlayer(player);
        guarded("player", "joins the world", () -> player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL));
        guarded("player", "logs in", () -> EventHooks.firePlayerLoggedIn(player));
    }

    void close() {
        if (player != null) {
            guarded("player", "logs out", () -> {
                player.closeContainer();
                EventHooks.firePlayerLoggedOut(player);
            });
            player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            player = null;
        }
        for (int i = 0; i < places; i++) guarded("area", "clear", cleared(i));
        // what walked or fell out of its place
        guarded("area", "clear", () -> level.getEntitiesOfClass(Entity.class, around(), e -> !(e instanceof net.minecraft.world.entity.player.Player))
                .forEach(Entity::discard));
        for (ChunkPos c : held) TestChunks.release(level, c);
        held.clear();
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(mobSpawning, server);
    }

    private AABB around() {
        return new AABB(X - 32, level.getMinBuildHeight(), Z - 32, X + SIDE * SPACING + 32, level.getMaxBuildHeight(), Z + SIDE * SPACING + 32);
    }

    /**
     * Takes away what earlier subjects left behind and every tick since pays for: entities away from the places, drops that lie for half a
     * minute, and chunks a command or a mod forced.
     */
    void sweep() {
        guarded("area", "sweep", () -> {
            AABB around = around();
            for (net.minecraft.server.level.ServerLevel l : server.getAllLevels()) {
                List<Entity> left = new java.util.ArrayList<>();
                for (Entity e : l.getAllEntities()) {
                    if (e == null || e instanceof net.minecraft.world.entity.player.Player || e.isPassenger() || e.isVehicle()) continue;
                    boolean drop = e instanceof net.minecraft.world.entity.item.ItemEntity || e instanceof net.minecraft.world.entity.ExperienceOrb;
                    if (drop ? e.tickCount > 600 : l != level || !around.intersects(e.getBoundingBox())) left.add(e);
                }
                left.forEach(Entity::discard);
                for (long chunk : l.getForcedChunks().toLongArray()) l.setChunkForced(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), false);
            }
        });
    }

    private Runnable cleared(int place) {
        return () -> clear(place, false);
    }

    /** The player dies, as of /kill: what mods do when a player dies and drops what is worn and carried. */
    void die() {
        GameRules.BooleanValue keep = level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean kept = keep.get();
        keep.set(false, server);
        player.mortal = true;
        try {
            player.kill();
        } finally {
            player.mortal = false;
            keep.set(kept, server);
        }
    }

    /**
     * The dead player comes back as a new one that takes over from the old, with the events of a respawn. Not through the server's player list, which
     * the driver's player is not in.
     */
    void respawn() {
        DrivePlayer dead = player;
        if (!dead.isRemoved()) dead.serverLevel().removePlayerImmediately(dead, Entity.RemovalReason.KILLED);
        DrivePlayer next = new DrivePlayer(server, level);
        next.restoreFrom(dead, false);
        Vec3 at = Vec3.atBottomCenterOf(corner(0).offset(1, 0, 1));
        next.moveTo(at.x, at.y, at.z, 0, 0);
        player = next;
        level.addRespawnedPlayer(next);
        next.setHealth(next.getMaxHealth());
        guarded("player", "respawns", () -> next.gameMode.changeGameModeForPlayer(GameType.SURVIVAL));
        guarded("player", "respawns", () -> EventHooks.firePlayerRespawnEvent(next, false));
    }

    /** The player changes dimension, with the events of a portal. */
    void travel(ServerLevel to, Vec3 at) {
        player.travels = true;
        try {
            player.changeDimension(new DimensionTransition(to, at, Vec3.ZERO, 0, 0, DimensionTransition.DO_NOTHING));
        } finally {
            player.travels = false;
        }
    }

    /**
     * One tick of keys held while riding, sent as the client's packets: forward, then to the side, then jump. A vehicle its rider's client moves is
     * also told it has moved a little.
     */
    void steer(int tick) {
        Entity vehicle = player.getVehicle();
        if (vehicle == null) return;
        player.connection.tick(); // notes the vehicle, without which the game takes no movement of it
        vehicle = player.getVehicle();
        if (vehicle == null) return;
        player.connection.handlePlayerInput(new ServerboundPlayerInputPacket(tick >= 10 && tick < 20 ? 1 : 0, 1, tick >= 20 && tick < 25, false));
        if (vehicle instanceof Boat) player.connection.handlePaddleBoat(new ServerboundPaddleBoatPacket(true, true));
        if (vehicle.getControllingPassenger() == player) {
            Vec3 from = vehicle.position();
            vehicle.setPos(from.add(Vec3.directionFromRotation(0, vehicle.getYRot()).scale(0.2)));
            ServerboundMoveVehiclePacket moved = new ServerboundMoveVehiclePacket(vehicle);
            vehicle.setPos(from);
            player.connection.handleMoveVehicle(moved);
        }
    }

    /** What the connection's tick does for a player. */
    void tickPlayer() {
        if (player == null || player.isRemoved()) enter();
        guarded("player", "tick of " + current, () -> player.doTick());
    }

    private void guarded(String object, String step, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException | LinkageError | AssertionError | StackOverflowError e) {
            failed("-", object, step, e);
        }
    }

    void failed(String mod, String object, String step, Throwable t) {
        String line = report.failed(mod, object, step, t);
        if (line != null) Drive.LOG.warn(line, t);
    }

    /**
     * A block entity that is still there after its block went: the block's removal did not take it along, and the next block at this place answers with it.
     * Reported with the block it belonged to, then taken out so that the next subject is not blamed.
     */
    private void leftBehind(BlockState had, BlockPos p) {
        net.minecraft.world.level.block.entity.BlockEntity stays = level.getChunkAt(p).getBlockEntities().get(p);
        if (stays == null) return;
        var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(had.getBlock());
        failed(block.getNamespace(), block.toString(), "removal", new IllegalStateException(
                "the block entity " + stays.getClass().getName() + " stayed after the block was replaced with " + level.getBlockState(p)));
        level.removeBlockEntity(p);
    }

    /** Takes everything of a place away and, with {@code floor}, lays its floor again. */
    void clear(int place, boolean floor) {
        BlockPos c = corner(place);
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(0, -2, 0), c.offset(SIZE - 1, 8, SIZE - 1))) {
            BlockState want = floor && p.getY() == Y - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
            BlockState had = level.getBlockState(p);
            if (had == want) continue;
            level.setBlock(p, want, flags);
            leftBehind(had, p);
        }
        for (Entity e : entities(place, Entity.class)) e.discard();
    }

    <T extends Entity> List<T> entities(int place, Class<T> type) {
        BlockPos c = corner(place);
        List<T> out = level.getEntitiesOfClass(type, new AABB(c.getX() - 1, Y - 8, c.getZ() - 1, c.getX() + SIZE + 1, Y + 16, c.getZ() + SIZE + 1),
                e -> !(e instanceof net.minecraft.world.entity.player.Player));
        return new ArrayList<>(out);
    }

    /** The player as a fresh one, standing in a place and looking at a point: nothing in the hands and pockets, no effect, no open window. */
    void ready(String what, BlockPos stand, Vec3 lookAt) {
        String before = current;
        current = what;
        if (player == null || player.isRemoved()) enter();
        if (player.isDeadOrDying()) respawn(); // a step between death and respawn failed
        if (player.serverLevel() != level) travel(level, Vec3.atBottomCenterOf(stand));
        GameType mode = player.gameMode.getGameModeForPlayer();
        if (mode != GameType.SURVIVAL) { // a mod's command or effect: a spectator's clicks reach no block and no item
            Drive.LOG.info("DRIVE the player was {} after '{}': back to survival", mode.getName(), before);
            player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        }
        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
        player.stopUsingItem();
        player.stopRiding();
        player.setShiftKeyDown(false);
        player.getInventory().clearContent();
        player.inventoryMenu.setCarried(ItemStack.EMPTY);
        player.getInventory().selected = 0;
        try {
            player.removeAllEffects();
        } catch (RuntimeException e) {
            // an effect whose removal changes the effects: its own step reports that, and every later step must not fail of it
            player.getActiveEffectsMap().clear();
        }
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(12); // hungry enough to eat
        place(stand, lookAt);
    }

    /** Moves the player there, looking at the point. */
    void place(BlockPos stand, Vec3 lookAt) {
        Vec3 at = Vec3.atBottomCenterOf(stand);
        Vec3 look = lookAt.subtract(at.add(0, player.getEyeHeight(), 0));
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) Math.toDegrees(-Math.atan2(look.y, Math.hypot(look.x, look.z)));
        player.moveTo(at.x, at.y, at.z, yaw, pitch);
        player.setYHeadRot(yaw);
        player.setDeltaMovement(Vec3.ZERO);
        player.setOnGround(true);
        player.resetFallDistance();
    }

    /** See {@link DriveReport#observed}. */
    void observed(String check, String mod, String object, String nothing) {
        report.observed(check, mod, object, nothing);
    }

    void hold(ItemStack stack) {
        // a window of what is in the hand is closed before the hand changes: its mod reads the item it was opened from
        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    }

    /** A right click on a face of a block, as the server handles it: the block, then the item on it, then the item in the air. */
    InteractionResult useOn(BlockPos pos, Direction face) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(face, 0.5), face, pos, false);
        InteractionResult result = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        if (result == InteractionResult.PASS && !player.getMainHandItem().isEmpty() && player.containerMenu == player.inventoryMenu) {
            result = use();
        }
        return result;
    }

    /** A right click in the air. */
    InteractionResult use() {
        return player.gameMode.useItem(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND);
    }
}
