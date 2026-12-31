package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BlockExperience1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** A translated mod's block says what experience it holds before a player's break touches it ({@link BlockExperience1201}). */
@Mixin(ServerPlayerGameMode.class)
public abstract class BlockExperienceAsked1201Mixin {
    @Shadow protected ServerLevel level;
    @Shadow @Final protected ServerPlayer player;

    @WrapMethod(method = "destroyBlock", require = 0)
    private boolean legacyconnector$askBefore(BlockPos pos, Operation<Boolean> original) {
        return BlockExperience1201.breaking(level, pos, player, () -> original.call(pos));
    }
}
