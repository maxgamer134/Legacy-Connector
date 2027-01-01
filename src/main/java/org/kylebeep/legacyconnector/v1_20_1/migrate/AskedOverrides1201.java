package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.phys.Vec3;

/**
 * Methods of 1.20.1 that the game itself called and a mod class may override, but which 1.21.1 removed or gave another shape. The loader marks a class
 * that overrides one with the interface here (forward/1.20.1/mc-bridges.tsv); the place in 1.21.1 that does the same work asks it again, and so do the
 * helpers that answer translated calls.
 */
public final class AskedOverrides1201 {
    private AskedOverrides1201() {}

    /** {@code ButtonBlock.press(state, level, pos)}. */
    public interface Press {
        void press(BlockState state, Level level, BlockPos pos);
    }

    /** {@code LeverBlock.pull(state, level, pos)}, which answered the new state. */
    public interface Pull {
        BlockState pull(BlockState state, Level level, BlockPos pos);
    }

    /** {@code PathNavigation.isInLiquid()}. */
    public interface InLiquid {
        boolean isInLiquid();
    }

    /** {@code MobEffectInstance.applyEffect(entity)}. */
    public interface ApplyEffect {
        void applyEffect(LivingEntity entity);
    }

    /** {@code ThrownTrident.isChanneling()}. */
    public interface Channeling {
        boolean isChanneling();
    }

    /** {@code Mob.getMeleeAttackRangeSqr(target)}. */
    public interface MeleeRange {
        double getMeleeAttackRangeSqr(LivingEntity target);
    }

    /** {@code BeehiveBlockEntity.addOccupant(bee, hasNectar)}. */
    public interface BeeEnters {
        void addOccupant(net.minecraft.world.entity.Entity bee, boolean hasNectar);
    }

    /** {@code BeehiveBlockEntity.addOccupantWithPresetTicks(bee, hasNectar, ticksInHive)}. */
    public interface BeeEntersAfter {
        void addOccupantWithPresetTicks(net.minecraft.world.entity.Entity bee, boolean hasNectar, int ticksInHive);
    }

    /** {@code Entity.getNameTagOffsetY()}. */
    public interface NameTagHeight {
        float getNameTagOffsetY();
    }

    /** {@code WalkNodeEvaluator.isDiagonalValid(root, xNode, zNode, diagonal)}. */
    public interface Diagonal {
        boolean isDiagonalValid(Node root, Node xNode, Node zNode, Node diagonal);
    }

    /**
     * {@code self} as {@code type} when its class overrides the old method, for the helper that answers calls of it; null when it does not, or when the call
     * is that override's own super call (the mark is used up), which wants Minecraft's answer.
     */
    public static <T> T own(Object self, Class<T> type, String key) {
        if (SuperCalls.consume(self, key) != null || !type.isInstance(self)) return null;
        return type.cast(self);
    }

    /** A button or lever being used: who does it, and whether the old method went on to Minecraft's own. */
    private static final class Use {
        private final Object block;
        private final Player player;
        private final Use outer;
        private boolean reached;

        private Use(Object block, Player player, Use outer) {
            this.block = block;
            this.player = player;
            this.outer = outer;
        }
    }

    private static final ThreadLocal<Use> USE = new ThreadLocal<>();

    /** The player Minecraft's own {@code press} or {@code pull} gets when a mod's override of the old one calls it; notes that it did. */
    static Player userOf(Object block) {
        Use use = USE.get();
        if (use == null || use.block != block) return null;
        use.reached = true;
        return use.player;
    }

    /**
     * 1.21.1's {@code press(state, level, pos, player)} of a button with the old {@code press}: 1.20.1 pressed it, then the caller played the click and sent
     * the game event. 1.21.1's own {@code press} does both, so they follow here only when the override did not reach it.
     */
    public static void press(Object self, BlockState state, Level level, BlockPos pos, Player player) {
        if (used(self, player, () -> ((Press) self).press(state, level, pos))) return;
        try {
            Click.SOUND.invokeExact((ButtonBlock) self, player, (net.minecraft.world.level.LevelAccessor) level, pos, true);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
        level.gameEvent(player, GameEvent.BLOCK_ACTIVATE, pos);
    }

    /** As {@link #press}, for a lever: the click and the event tell whether the state the old {@code pull} answered is on. */
    public static void pull(Object self, BlockState state, Level level, BlockPos pos, Player player) {
        BlockState[] now = {state};
        if (used(self, player, () -> now[0] = ((Pull) self).pull(state, level, pos))) return;
        boolean on = now[0].getValue(LeverBlock.POWERED);
        level.playSound(player, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, on ? 0.6F : 0.5F);
        level.gameEvent(player, on ? GameEvent.BLOCK_ACTIVATE : GameEvent.BLOCK_DEACTIVATE, pos);
    }

    static boolean used(Object block, Player player, Runnable old) {
        Use use = new Use(block, player, USE.get());
        USE.set(use);
        try {
            old.run();
        } finally {
            if (use.outer == null) USE.remove();
            else USE.set(use.outer);
        }
        return use.reached;
    }

    private static final class Click {
        private static final MethodHandle SOUND;

        static {
            try {
                SOUND = MethodHandles.privateLookupIn(ButtonBlock.class, MethodHandles.lookup()).findVirtual(ButtonBlock.class, "playSound",
                        MethodType.methodType(void.class, Player.class, net.minecraft.world.level.LevelAccessor.class, BlockPos.class, boolean.class));
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    /** 1.21.1's {@code isWithinMeleeAttackRange(target)} (boxes) of a mob with its own reach: 1.20.1 compared the squared distance with it. */
    public static boolean withinMeleeRange(Object self, LivingEntity target) {
        return Members1201Compat.perceivedTargetDistanceSquareForMeleeAttack((Mob) self, target) <= ((MeleeRange) self).getMeleeAttackRangeSqr(target);
    }

    /** The name tag attachment of an entity with its own tag height; the renderer adds the 0.5 that 1.20.1 had in the method. */
    public static Vec3 nameTag(Object entity, Vec3 attachment) {
        return entity instanceof NameTagHeight own ? new Vec3(0.0D, own.getNameTagOffsetY() - 0.5D, 0.0D) : attachment;
    }

    private static final ThreadLocal<Node[]> SIDES = new ThreadLocal<>();

    /**
     * 1.21.1 asks for the two sides before it makes the diagonal node, 1.20.1 asked once with all four: the sides are kept for {@link #diagonal} and the
     * node is made in any case, as before.
     */
    public static boolean diagonalSides(Object self, Node root, Node xNode, Node zNode) {
        SIDES.set(new Node[] {root, xNode, zNode});
        return true;
    }

    public static boolean diagonal(Object self, Node diagonal) {
        Node[] sides = SIDES.get();
        SIDES.remove();
        return sides != null && ((Diagonal) self).isDiagonalValid(sides[0], sides[1], sides[2], diagonal);
    }

    /** Whether a trident says itself that it channels; one whose stack holds the enchantment is 1.21.1's own business. */
    private static boolean channels(Object trident) {
        return trident instanceof Channeling own && own.isChanneling() && !MiddleCompat.hasChanneling(((ThrownTrident) trident).getWeaponItem());
    }

    /** 1.20.1's end of {@code ThrownTrident.onHitEntity}: lightning on what was hit; true when it struck (the thunder replaces the sound of the hit). */
    public static boolean strikesHit(ThrownTrident trident, BlockPos at) {
        return trident.level() instanceof ServerLevel level && level.isThundering() && channels(trident) && strike(level, trident, at, at);
    }

    /** 1.20.1's {@code LightningRodBlock.onProjectileHit}: lightning on the rod, one block above it. */
    public static void strikesRod(Projectile projectile, Level level, BlockPos rod) {
        if (level.isThundering() && channels(projectile) && strike(level, projectile, rod, rod.above())) {
            level.playSound(null, rod, SoundEvents.TRIDENT_THUNDER.value(), SoundSource.WEATHER, 5.0F, 1.0F);
        }
    }

    private static boolean strike(Level level, Projectile trident, BlockPos open, BlockPos at) {
        if (!level.canSeeSky(open)) return false;
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(Vec3.atBottomCenterOf(at));
            bolt.setCause(trident.getOwner() instanceof ServerPlayer player ? player : null);
            level.addFreshEntity(bolt);
        }
        return true;
    }
}
