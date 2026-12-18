package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The player's double-tap-jump window (legacy {@code EntityPlayer.flyToggleTimer}). */
@Mixin(Player.class)
public interface PlayerJumpTriggerAccess {
    @Accessor("jumpTriggerTime")
    int legacyconnector$jumpTriggerTime();

    @Accessor("jumpTriggerTime")
    void legacyconnector$setJumpTriggerTime(int ticks);
}
