package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;

/**
 * Beds of 1.7.10 and 1.12.2 mods. Their blocks answer NeoForge's {@code isBed}, but have no modern {@code FACING} property (the direction is in the
 * metadata), and the game does three things only for a block that has one: the rules of lying down (night, distance, monsters), the respawn point and
 * the place beside the bed a sleeper gets up to, where it would even fail on the missing property.
 */
public final class HostedBeds {
    /** A block that stands for a legacy one. */
    public interface Host {}

    private static boolean installed;

    /** A version's say in the time of sleeping: true (now), false (not now), or null (by night, as always). */
    @FunctionalInterface
    public interface Time {
        Boolean allows(ServerPlayer player, BlockPos pos, BlockState bed);
    }

    /** 1.12.2's {@code SleepingTimeCheckEvent}; 1.7.10 had none. */
    private static volatile Time time = (player, pos, bed) -> null;

    /** Whether a hosted mob keeps the player awake. The game asks its own Monster class, which no hosted mob has. */
    private static final java.util.List<java.util.function.BiPredicate<net.minecraft.world.entity.Entity, Player>> KEEP_AWAKE = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** The setSpawn argument of a legacy wakeUpPlayer that is running on this thread; none while the game itself wakes somebody. */
    private static final ThreadLocal<Boolean> SETS_SPAWN = new ThreadLocal<>();

    private HostedBeds() {}

    public static synchronized void install(IEventBus game) {
        if (installed) return;
        installed = true;
        game.addListener(EventPriority.HIGHEST, HostedBeds::liesDown);
        game.addListener(HostedBeds::wakesUp);
    }

    public static void askTime(Time asked) {
        time = asked;
    }

    /** A version's hostile mobs, which let nobody near them sleep. */
    public static void askMobs(java.util.function.BiPredicate<net.minecraft.world.entity.Entity, Player> keepsAwake) {
        KEEP_AWAKE.add(keepsAwake);
    }

    static boolean hostedKeepsAwake(net.minecraft.world.entity.Entity mob, Player player) {
        for (var version : KEEP_AWAKE) {
            if (version.test(mob, player)) return true;
        }
        return false;
    }

    /** Runs a legacy {@code wakeUpPlayer(immediately, updateWorld, setSpawn)}: whether the bed becomes the spawn point is the caller's choice. */
    public static void waking(boolean setSpawn, Runnable wake) {
        Boolean outer = SETS_SPAWN.get();
        SETS_SPAWN.set(setSpawn);
        try {
            wake.run();
        } finally {
            if (outer == null) SETS_SPAWN.remove();
            else SETS_SPAWN.set(outer);
        }
    }

    /**
     * Whether waking up makes the bed the spawn point. The game's own calls on the server said so when they did not wake at once; the client, which
     * wakes a player when the server tells it, never did.
     */
    public static boolean setsSpawn(boolean client, boolean immediately) {
        Boolean asked = SETS_SPAWN.get();
        return asked != null ? asked : !client && !immediately;
    }

    /** An old mod's own call to lie down is running on this thread. */
    private static final ThreadLocal<Boolean> ASKED_BY_OLD = new ThreadLocal<>();

    /**
     * Runs an old mod's call to lie down. It may name any block (a tent, a hammock, the ground): the old game went through its rules there too, while
     * the modern one has none for a block without a direction and lets the player sleep by day.
     */
    public static <T> T asked(java.util.function.Supplier<T> liesDown) {
        Boolean outer = ASKED_BY_OLD.get();
        ASKED_BY_OLD.set(true);
        try {
            return liesDown.get();
        } finally {
            if (outer == null) ASKED_BY_OLD.remove();
        }
    }

    static boolean isTime(ServerPlayer player, BlockPos pos, BlockState bed, boolean day) {
        Boolean own = time.allows(player, pos, bed);
        return own != null ? own : !day;
    }

    /** Whether the state is a mod's bed whose direction the game cannot read. */
    public static boolean isBed(Level level, BlockPos pos, BlockState state, LivingEntity sleeper) {
        return state.getBlock() instanceof Host && !state.hasProperty(HorizontalDirectionalBlock.FACING) && state.isBed(level, pos, sleeper);
    }

    /** Before the mods' own handlers, which may answer otherwise. */
    static void liesDown(CanPlayerSleepEvent e) {
        ServerPlayer player = e.getEntity();
        if (isBed(player.level(), e.getPos(), e.getState(), player)) {
            if (e.getProblem() == null) e.setProblem(problem(player, e.getPos(), e.getState(), e.getState().getBedDirection(player.level(), e.getPos())));
        } else if (ASKED_BY_OLD.get() != null) {
            // the old game looked at the time before the distance, and never at what stands over the bed
            e.setProblem(problem(player, e.getPos(), e.getState(), e.getState().getOptionalValue(HorizontalDirectionalBlock.FACING).orElse(null)));
        } else if (e.getProblem() == null || e.getProblem() == Player.BedSleepingProblem.NOT_POSSIBLE_NOW) {
            // a bed whose rules the game has just gone through: the mods have their say in the time here too, and the monsters come after it
            Boolean own = time.allows(player, e.getPos(), e.getState());
            if (Boolean.FALSE.equals(own)) e.setProblem(Player.BedSleepingProblem.NOT_POSSIBLE_NOW);
            else if (Boolean.TRUE.equals(own) && e.getProblem() != null) {
                // the game stopped at the time and looked for no monsters: its own are counted as it does, around the middle of the bed
                boolean awake = !player.isCreative() && (monstersNear(player, around(Vec3.atBottomCenterOf(e.getPos())), true) || hostedNear(player, e.getPos()));
                e.setProblem(awake ? Player.BedSleepingProblem.NOT_SAFE : null);
            } else if (e.getProblem() == null && !player.isCreative() && hostedNear(player, e.getPos())) {
                e.setProblem(Player.BedSleepingProblem.NOT_SAFE); // the game counted its own monsters only
            }
        }
    }

    /**
     * The old game's rules of lying down, in its order. Monsters count for a creative player too, as they did (the modern game excuses creative players
     * from them). Without a direction only the place itself counts, measured from its corner. A mod's PlayerSleepInBedEvent handler, which the old game asked before these rules, is asked after them and has the last word.
     */
    static Player.BedSleepingProblem problem(ServerPlayer player, BlockPos pos, BlockState state, net.minecraft.core.Direction direction) {
        Level level = player.level();
        if (player.isSleeping() || !player.isAlive()) return Player.BedSleepingProblem.OTHER_PROBLEM;
        if (!level.dimensionType().natural()) return Player.BedSleepingProblem.NOT_POSSIBLE_HERE;
        if (!isTime(player, pos, state, level.isDay())) return Player.BedSleepingProblem.NOT_POSSIBLE_NOW;
        boolean near = direction == null ? reaches(player.position(), Vec3.atLowerCornerOf(pos))
                : reaches(player.position(), pos) || reaches(player.position(), pos.relative(direction.getOpposite()));
        if (!near) return Player.BedSleepingProblem.TOO_FAR_AWAY;
        return monstersNear(player, around(Vec3.atLowerCornerOf(pos)), true) || hostedNear(player, pos) ? Player.BedSleepingProblem.NOT_SAFE : null;
    }

    static AABB around(Vec3 bed) {
        return new AABB(bed.x - 8, bed.y - 5, bed.z - 8, bed.x + 8, bed.y + 5, bed.z + 8);
    }

    /** Old mods' hostile mobs, from the bed's corner, as both old games measured it. */
    private static boolean hostedNear(ServerPlayer player, BlockPos pos) {
        return monstersNear(player, around(Vec3.atLowerCornerOf(pos)), false);
    }

    /** Monsters of the game's own class ({@code game}) or else those of old mods. */
    private static boolean monstersNear(ServerPlayer player, AABB around, boolean game) {
        return !player.level().getEntitiesOfClass(LivingEntity.class, around, m -> keepsAwake(m, player, game)).isEmpty();
    }

    static boolean keepsAwake(LivingEntity mob, Player player, boolean game) {
        return mob instanceof Monster monster ? game && monster.isPreventingPlayerRest(player) : !game && hostedKeepsAwake(mob, player);
    }

    static boolean reaches(Vec3 player, BlockPos bed) {
        return reaches(player, Vec3.atBottomCenterOf(bed));
    }

    private static boolean reaches(Vec3 player, Vec3 at) {
        return Math.abs(player.x - at.x) <= 3 && Math.abs(player.y - at.y) <= 2 && Math.abs(player.z - at.z) <= 3;
    }

    /** Getting up by oneself or in the morning made the bed the spawn point; being hurt or losing the bed did not. A mod that wakes somebody says so itself. */
    private static void wakesUp(PlayerWakeUpEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer player) || !setsSpawn(false, e.wakeImmediately())) return;
        var pos = player.getSleepingPos().orElse(null);
        if (pos == null || !player.level().hasChunkAt(pos) || !isBed(player.level(), pos, player.level().getBlockState(pos), player)) return;
        player.setRespawnPosition(player.level().dimension(), pos, player.getYRot(), false, true);
    }

    /** Before the game's {@code stopSleeping}: frees the mod's bed and puts the sleeper beside it, which the game can only do by the property. */
    public static void leave(LivingEntity sleeper) {
        var pos = sleeper.getSleepingPos().orElse(null);
        Level level = sleeper.level();
        if (pos == null || !level.hasChunkAt(pos)) return;
        BlockState state = level.getBlockState(pos);
        if (!isBed(level, pos, state, sleeper)) return;
        state.setBedOccupied(level, pos, sleeper, false);
        var spot = state.getRespawnPosition(sleeper.getType(), level, pos, sleeper.getYRot());
        Vec3 beside = spot.isPresent() ? spot.get().position() : Vec3.atBottomCenterOf(pos.above()).add(0, 0.1, 0);
        Vec3 towards = Vec3.atBottomCenterOf(pos).subtract(beside).normalize();
        sleeper.setPos(beside.x, beside.y, beside.z);
        sleeper.setYRot((float) Mth.wrapDegrees(Mth.atan2(towards.z, towards.x) * 180 / Math.PI - 90));
        sleeper.setXRot(0);
        sleeper.clearSleepingPos();
    }
}
