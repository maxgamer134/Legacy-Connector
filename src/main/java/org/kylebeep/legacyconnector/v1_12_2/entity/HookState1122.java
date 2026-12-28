package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/**
 * Per-host state of the modern hooks handed to the legacy object (the fall being processed), the shared hook bodies of the hosts,
 * and the checks for whether a legacy class changed a hook at all (otherwise the host keeps the vanilla behaviour).
 */
final class HookState1122 {
    /** The vanilla causeFallDamage of the host. */
    interface FallFunction {
        boolean apply(float distance, float multiplier, DamageSource source);
    }

    boolean inFall;
    private DamageSource fallSource;
    private boolean fallResult;

    /** Runs the legacy {@code fall} for a modern landing; its base hands it back through {@link #superFall}. */
    boolean fall(Entity legacy, float distance, float multiplier, DamageSource source) {
        fallSource = source;
        fallResult = false;
        inFall = true;
        try {
            legacy.fall(distance, multiplier);
        } finally {
            inFall = false;
            fallSource = null;
        }
        return fallResult;
    }

    void superFall(float distance, float multiplier, FallFunction vanilla, DamageSource fallback) {
        boolean was = inFall;
        inFall = true;
        try {
            fallResult = vanilla.apply(distance, multiplier, fallSource != null ? fallSource : fallback);
        } finally {
            inFall = was;
        }
    }

    static EnumHand hand(InteractionHand hand) {
        return hand == InteractionHand.OFF_HAND ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
    }

    static InteractionResult result(EnumActionResult r, boolean client) {
        if (r == null) return InteractionResult.PASS;
        return switch (r) {
            case SUCCESS -> InteractionResult.SUCCESS;
            case FAIL -> InteractionResult.FAIL;
            default -> InteractionResult.PASS;
        };
    }

    /** Entity.processInitialInteract: right-clicking the entity. */
    static InteractionResult interact(Entity legacy, Player player, InteractionHand hand, boolean client) {
        if (!(EntityBridge1122.wrap(player) instanceof EntityPlayer p)) return InteractionResult.PASS;
        try {
            return legacy.processInitialInteract(p, hand(hand)) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        } finally {
            LiveStacks1122.flushAll();
        }
    }

    /** Entity.applyPlayerInteraction: right-clicking a point on the entity (armor stands). */
    static InteractionResult interactAt(Entity legacy, Player player, net.minecraft.world.phys.Vec3 vec, InteractionHand hand) {
        if (!Hosts1122.answers(legacy.getClass(), "applyPlayerInteraction", EntityPlayer.class,
                legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.class, EnumHand.class)) {
            return InteractionResult.PASS;
        }
        if (!(EntityBridge1122.wrap(player) instanceof EntityPlayer p)) return InteractionResult.PASS;
        try {
            return result(legacy.applyPlayerInteraction(p, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(vec), hand(hand)),
                    player.level().isClientSide());
        } finally {
            LiveStacks1122.flushAll();
        }
    }

    static void startTracking(Entity legacy, net.minecraft.server.level.ServerPlayer player) {
        if (EntityBridge1122.wrap(player) instanceof EntityPlayerMP p) legacy.addTrackingPlayer(p);
    }

    static void stopTracking(Entity legacy, net.minecraft.server.level.ServerPlayer player) {
        if (EntityBridge1122.wrap(player) instanceof EntityPlayerMP p) legacy.removeTrackingPlayer(p);
    }

    static legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt wrapBolt(net.minecraft.world.entity.LightningBolt bolt) {
        return EntityBridge1122.wrap(bolt) instanceof legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt b ? b : null;
    }

    /** Whether the legacy class places its passengers itself (updatePassenger or getMountedYOffset changed). */
    static boolean customRider(Entity legacy) {
        return customRider(legacy.getClass());
    }

    /** 1.8's vehicles override {@code updateRiderPosition}, the ones after it {@code updatePassenger}. */
    static boolean customRider(Class<?> c) {
        return Hosts1122.answers(c, "updatePassenger", Entity.class) || Hosts1122.overrides(c, "updateRiderPosition")
                || Hosts1122.answers(c, "getMountedYOffset");
    }

    /** Whether the legacy class interpolates the server position itself (boats and carts do). */
    static boolean customLerp(Entity legacy) {
        return Hosts1122.overrides(legacy.getClass(), "setPositionAndRotationDirect", double.class, double.class, double.class, float.class, float.class,
                int.class, boolean.class) || legacy.mcc$answers("setPositionAndRotationDirect");
    }

    // ------------------------------------------------------------------ hooks of 1.12's Entity that modern movement code reaches

    boolean inFallState;
    boolean inLadder;

    void fallState(Entity legacy, double y, boolean onGround, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos) {
        var legacyState = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state);
        inFallState = true;
        try {
            legacy.mcc$updateFallState(y, onGround, legacyState, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos));
        } finally {
            inFallState = false;
        }
    }

    boolean ladder(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase legacy) {
        inLadder = true;
        try {
            return legacy.isOnLadder();
        } finally {
            inLadder = false;
        }
    }

    static boolean customWalking(Entity legacy) {
        return Hosts1122.answers(legacy.getClass(), "canTriggerWalking");
    }

    static boolean customFallState(Entity legacy) {
        return Hosts1122.answers(legacy.getClass(), "updateFallState", double.class, boolean.class,
                legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class);
    }

    /**
     * The fire an entity stands in burns it through its own {@code dealFireDamage} (fire-proof items and vehicles leave it empty); true when the mod
     * has one and it was asked. Fire damage of an entity that burns, and of campfires, is a hit like any other.
     */
    static boolean ownFireDamage(Entity legacy, DamageSource source, float amount) {
        if (!source.is(net.minecraft.world.damagesource.DamageTypes.IN_FIRE) || !Hosts1122.overrides(legacy.getClass(), "dealFireDamage", int.class)) return false;
        legacy.mcc$dealFireDamage(Math.max(1, Math.round(amount)));
        return true;
    }

    /** The lava an entity touches burns it through its own {@code setOnFireFromLava}; true when the mod has one and it was asked. */
    static boolean ownLavaDamage(Entity legacy) {
        if (legacy == null || !Hosts1122.overrides(legacy.getClass(), "setOnFireFromLava")) return false;
        legacy.mcc$setOnFireFromLava();
        return true;
    }

    static boolean customStepSound(Entity legacy) {
        return Hosts1122.answers(legacy.getClass(), "playStepSound", legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class,
                legacyconnector.v1_12_2.net.minecraft.block.Block.class);
    }

    /** The mod answers the middle click: its own getPickedResult, or (Forge's minecarts pick their cart item) its own getCartItem. */
    static boolean customPick(Entity legacy) {
        return Hosts1122.overrides(legacy.getClass(), "getPickedResult", legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.class)
                || legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart && Hosts1122.overrides(legacy.getClass(), "getCartItem");
    }
}
