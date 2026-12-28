package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The time of a level whose data a 1.14 or 1.15 mod replaced with its own (a dimension with its own day: {@code world.worldInfo = ...}). Those versions
 * counted the time of every level in {@code Level.tickTime} and set it through the level's data; the data derived from the overworld ignored that, a mod's
 * own kept it. 1.21.1 counts the overworld's only, so such a level's time, and with it its scheduled block ticks, stood still.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelOwnTime1152Mixin {
    @Shadow
    @Final
    private boolean tickTime;

    @Shadow
    @Final
    private ServerLevelData serverLevelData;

    /** The mod's data of this level, or null: the game reads one object through two fields, the mod replaced the one of its version. */
    private ServerLevelData legacyconnector$own() {
        return ((ServerLevel) (Object) this).getLevelData() instanceof ServerLevelData data && data != serverLevelData ? data : null;
    }

    @Inject(method = "tickTime", at = @At("HEAD"))
    private void legacyconnector$countOwnTime(CallbackInfo ci) {
        ServerLevelData own = tickTime ? null : legacyconnector$own();
        if (own == null) return;
        own.setGameTime(own.getGameTime() + 1L);
        if (own.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) own.setDayTime(own.getDayTime() + 1L);
    }

    @Inject(method = "setDayTime", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$setOwnTime(long time, CallbackInfo ci) {
        ServerLevelData own = legacyconnector$own();
        if (own == null) return;
        own.setDayTime(time);
        ci.cancel();
    }
}
