package org.kylebeep.legacyconnector.mixin;

import com.google.gson.JsonElement;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootTable;
import org.kylebeep.legacyconnector.v1_12_2.bridge.LootPoolProvenance1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LootDataType.class)
public abstract class LootPoolProvenanceMixin {
    @WrapMethod(method = "deserialize")
    private <V> Optional<?> legacyconnector$withLootSource(Identifier id, DynamicOps<V> ops, V raw, Operation<Optional<?>> original) {
        JsonElement json = null;
        try {
            if ((Object) this == LootDataType.TABLE) json = ops.convertTo(JsonOps.INSTANCE, raw);
        } catch (RuntimeException | LinkageError ex) {
            LootPoolProvenance1122.failed("JSON conversion", ex);
        }
        LootPoolProvenance1122.enter(json);
        try {
            Optional<?> result = original.call(id, ops, raw);
            LootPoolProvenance1122.checkHook((Object) this == LootDataType.TABLE, result);
            return result;
        } finally { LootPoolProvenance1122.exit(); }
    }
    @WrapOperation(method = "lambda$deserialize$3", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/event/EventHooks;loadLootTable(Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/resources/Identifier;Lnet/minecraft/world/level/storage/loot/LootTable;)Lnet/minecraft/world/level/storage/loot/LootTable;", remap = false), require = 0)
    private LootTable legacyconnector$captureLootSource(HolderLookup.Provider provider, Identifier id, LootTable table, Operation<LootTable> original) {
        LootPoolProvenance1122.capture(table);
        // after the handlers: a null entry one of them added would fail the validation of every table
        return org.kylebeep.legacyconnector.v1_20_1.migrate.LootNullEntries1201.dropNullEntries(id, original.call(provider, id, table));
    }

    /** The same call in the older 21.1 builds, whose event has no registries yet (read from 21.1.127 and 21.1.172). */
    @WrapOperation(method = "lambda$deserialize$3", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/event/EventHooks;loadLootTable(Lnet/minecraft/resources/Identifier;Lnet/minecraft/world/level/storage/loot/LootTable;)Lnet/minecraft/world/level/storage/loot/LootTable;", remap = false), require = 0)
    private LootTable legacyconnector$captureLootSourceOldBuild(Identifier id, LootTable table, Operation<LootTable> original) {
        LootPoolProvenance1122.capture(table);
        return org.kylebeep.legacyconnector.v1_20_1.migrate.LootNullEntries1201.dropNullEntries(id, original.call(id, table));
    }
}
