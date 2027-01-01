package legacyconnector.v1_7_10.api.player.server;

import org.kylebeep.legacyconnector.core.swap.SwapSlot;
import org.kylebeep.legacyconnector.v1_6_4.bridge.PlayerHooks;

/**
 * An add-on's object for one player ({@link ServerPlayerAPI}): {@code beforeX}, {@code X} (instead of the game's) and {@code afterX} for a player method X. The
 * methods here are what an override's {@code super.X(...)} reaches: the override registered before it, or the game's own code.
 */
public abstract class ServerPlayerBase {
    protected final legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP player;

    public ServerPlayerBase(ServerPlayerAPI playerAPI) {
        this.player = playerAPI.player;
    }

    public void onUpdate() {
        PlayerHooks.next(this, player, SwapSlot.TICK);
    }

    public void onLivingUpdate() {
        PlayerHooks.next(this, player, SwapSlot.LIVING_UPDATE);
    }

    public void updateRidden() {
        PlayerHooks.next(this, player, SwapSlot.RIDE);
    }

    public void moveEntity(double x, double y, double z) {
        PlayerHooks.next(this, player, SwapSlot.MOVE, x, y, z);
    }

    public void moveEntityWithHeading(float strafe, float forward) {
        PlayerHooks.next(this, player, SwapSlot.TRAVEL, strafe, forward);
    }

    public boolean attackEntityFrom(legacyconnector.v1_7_10.net.minecraft.util.DamageSource source, float amount) {
        return (Boolean) PlayerHooks.next(this, player, SwapSlot.HURT, source, amount);
    }

    public boolean isSneaking() {
        return (Boolean) PlayerHooks.next(this, player, SwapSlot.SNEAKING);
    }

    public boolean isSprinting() {
        return (Boolean) PlayerHooks.next(this, player, SwapSlot.SPRINTING);
    }

    public boolean isEntityInsideOpaqueBlock() {
        return (Boolean) PlayerHooks.next(this, player, SwapSlot.IN_WALL);
    }

    public float getEyeHeight() {
        return (Float) PlayerHooks.next(this, player, SwapSlot.EYE_HEIGHT);
    }

    public void jump() {
        PlayerHooks.next(this, player, SwapSlot.JUMP);
    }

    public boolean isOnLadder() {
        return (Boolean) PlayerHooks.next(this, player, SwapSlot.LADDER);
    }

    public void addExhaustion(float amount) {
        PlayerHooks.next(this, player, SwapSlot.EXHAUSTION, amount);
    }

    public boolean canTriggerWalking() {
        return (Boolean) PlayerHooks.next(this, player, SwapSlot.WALKING);
    }

    public void addMovementStat(double x, double y, double z) {
        PlayerHooks.next(this, player, SwapSlot.MOVEMENT_STAT, x, y, z);
    }

    // told of it after the game has decided: nothing of the game's to run

    public void onDeath(legacyconnector.v1_7_10.net.minecraft.util.DamageSource source) {}

    public void onKillEntity(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase killed) {}

    // the game saves its own part by itself

    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {}

    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {}
}
