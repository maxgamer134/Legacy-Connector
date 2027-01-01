package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Function;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.core.UnreadHosted;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** What a player rode is saved with the player: a hosted mod's vehicle that cannot be read stays in the world as its marker ({@link UnreadHosted#vehicle}). */
@Mixin(PlayerList.class)
abstract class UnreadVehicleMixin {
    @WrapOperation(method = "placeNewPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityType;"
            + "loadEntityRecursive(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/world/level/Level;Ljava/util/function/Function;)Lnet/minecraft/world/entity/Entity;"))
    private Entity legacyconnector$keepWhatFailed(CompoundTag tag, Level level, Function<Entity, Entity> into, Operation<Entity> load) {
        return UnreadHosted.vehicle(tag, () -> load.call(tag, level, into));
    }
}
