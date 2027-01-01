package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Nameable;
import net.minecraft.world.level.storage.loot.functions.CopyNameFunction;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CopiedNames1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.20.1's {@code copy_name} asked {@code hasCustomName()} and copied {@code getDisplayName()}; 1.21.1 copies {@code getCustomName()}. A block entity with a
 * {@code hasCustomName()} of its own and no {@code getCustomName()} (an enchanting table that keeps the name of its item) lost its name when it was broken.
 * A translated mod's class is asked just as it was, so a {@code getName()} or {@code getDisplayName()} of its own counts too ({@link CopiedNames1201}).
 * Without such an override {@code hasCustomName()} is false whenever there is no custom name, so nothing changes for anything else.
 */
@Mixin(CopyNameFunction.class)
public abstract class CopyNameOwnHasNameLegacy1201Mixin {
    @WrapOperation(method = "run", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/Nameable;getCustomName()Lnet/minecraft/network/chat/Component;"))
    private Component legacyconnector$ownHasName(Nameable named, Operation<Component> original) {
        if (org.kylebeep.legacyconnector.util.LegacyCallers.fromTranslatedJar(named.getClass())) return CopiedNames1201.name(named);
        Component name = original.call(named);
        return name == null && named.hasCustomName() ? named.getDisplayName() : name;
    }
}
