package org.kylebeep.legacyconnector.core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * Two things the view of the own player did up to 1.12.2 and no longer does, as far as old code causes them.
 *
 * <p>The turn: {@code EntityRenderer.orientCamera} drew the yaw and pitch between those of the last tick and of this one. The modern player's view takes
 * the newest angles as they are, which is the same for the mouse (it moves both), but a player turned by a mod in a tick jumped twenty times a second.</p>
 *
 * <p>The tilt: {@code setupViewBobbing} ended with a turn by {@code cameraPitch}, down while falling and up while climbing. The modern game has given that up, and its
 * own movement stays without it. Where old code moves the player itself (a {@code moveEntityWithHeading} it took over: a flight), its view tilts as it did, and a tilt
 * that old code writes itself is the view's.</p>
 */
public final class OldView {
    private static final int NEVER = Integer.MIN_VALUE;

    /** The tick of the own player in which old code last turned or moved it. */
    private static int turnedAt = NEVER, movedAt = NEVER;
    private static float tilt, tiltBefore;
    private static final Written TILT = new Written(), TILT_BEFORE = new Written();

    private OldView() {}

    /** Old code wrote the yaw or the pitch of {@code entity} itself (the mouse's way, {@code setAngles}, moves the last tick's angles along). Called on a client only. */
    public static void turned(Entity entity) {
        if (isOwn(entity)) turnedAt = entity.tickCount;
    }

    /** Old code carried out the movement of {@code entity} in place of the game. Called on a client only. */
    public static void moved(Entity entity) {
        if (isOwn(entity)) movedAt = entity.tickCount;
    }

    /** Old code wrote {@code cameraPitch} of {@code entity}, which was {@code old} until then. Called on a client only. */
    public static void wroteTilt(Entity entity, float old, float value) {
        if (isOwn(entity)) tilt = TILT.write(tilt, old, value);
    }

    /** The same for {@code prevCameraPitch}. */
    public static void wroteTiltBefore(Entity entity, float old, float value) {
        if (isOwn(entity)) tiltBefore = TILT_BEFORE.write(tiltBefore, old, value);
    }

    /**
     * A tilt as old code writes it. The field of old code also holds the tilt of an ordinary fall, which the view leaves out. So code that puts aside what it read, draws
     * with a value of its own and writes the old one back (a camera's picture) has to leave the view as it was.
     */
    static final class Written {
        private boolean under;
        private float read, shown;

        /** What the view shows after {@code value} took the place of {@code old} in the field; {@code view} is what it showed. */
        float write(float view, float old, float value) {
            if (value == old) return view;
            if (under && value == read) {
                under = false;
                return shown;
            }
            if (!under) {
                under = true;
                read = old;
                shown = view;
            }
            return value;
        }

        void nextTick() {
            under = false;
        }
    }

    private static boolean isOwn(Entity entity) {
        var mc = Minecraft.getInstance();
        return mc != null && entity != null && entity == mc.player;
    }

    /** The yaw the view has in a frame: {@code now}, or between {@code before} and it while a turn of old code is under way. */
    public static float yaw(Entity player, float before, float now, float partialTick) {
        return turnedAt == player.tickCount && before != now ? Mth.rotLerp(partialTick, before, now) : now;
    }

    /**
     * The yaw of a rider's view, {@code now} in the game's words: the head's, which follows the player once a tick. The old view took the player's own yaw on a vehicle as
     * on foot; so it does on an old mod's vehicle and wherever old code turns the rider.
     */
    public static float riderYaw(Entity rider, float now, float partialTick) {
        return riderYaw(rider.getVehicle() instanceof org.kylebeep.legacyconnector.core.SolidBoxes.Owner || turnedAt == rider.tickCount, rider.yRotO, rider.getYRot(), now,
                partialTick);
    }

    static float riderYaw(boolean old, float before, float yaw, float now, float partialTick) {
        return old ? Mth.rotLerp(partialTick, before, yaw) : now;
    }

    public static float pitch(Entity player, float before, float now, float partialTick) {
        return turnedAt == player.tickCount && before != now ? Mth.lerp(partialTick, before, now) : now;
    }

    /** After each step of the own player ({@code EntityPlayer.onLivingUpdate}, where the old game moved {@code cameraPitch} on). */
    public static void step(LocalPlayer player) {
        if (movedAt == NEVER && tilt == 0.0F && tiltBefore == 0.0F) return;
        step(movedAt == player.tickCount, player.onGround() || player.getHealth() <= 0.0F, player.getDeltaMovement().y);
    }

    static void step(boolean byOldCode, boolean level, double motionY) {
        TILT.nextTick();
        TILT_BEFORE.nextTick();
        tiltBefore = tilt;
        float target = !byOldCode || level ? 0.0F : (float) (Math.atan(-motionY * 0.2F) * 15.0D);
        tilt += (target - tilt) * 0.8F;
        if (target == 0.0F && Math.abs(tilt) < 1.0E-4F) tilt = 0.0F;
    }

    /** The tilt of this frame in degrees, downwards positive; 0 when no old code moves the player. */
    public static float tilt(float partialTick) {
        return tilt == 0.0F && tiltBefore == 0.0F ? 0.0F : Mth.lerp(partialTick, tiltBefore, tilt);
    }
}
