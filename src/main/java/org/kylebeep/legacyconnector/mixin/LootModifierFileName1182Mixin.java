package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.loot.LootModifierManager;
import org.kylebeep.legacyconnector.v1_18_2.loot.Loot1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A loot modifier serializer of 1.18.2 or older is given the name of the file it reads ({@link Loot1182#reading}). */
@Mixin(LootModifierManager.class)
public abstract class LootModifierFileName1182Mixin {
    @WrapOperation(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/serialization/Codec;parse(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;"))
    private DataResult<?> legacyconnector$fileName(Codec<?> codec, DynamicOps<?> ops, Object json, Operation<DataResult<?>> original, @Local ResourceLocation file) {
        return Loot1182.reading(file, () -> original.call(codec, ops, json));
    }
}
