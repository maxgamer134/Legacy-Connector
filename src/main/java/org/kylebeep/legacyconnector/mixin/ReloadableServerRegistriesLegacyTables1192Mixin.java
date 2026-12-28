package org.kylebeep.legacyconnector.mixin;

import com.google.gson.JsonElement;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.loot.LootDataType;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.19.2 mods hook the loot tables' JSON as {@code LootTables.apply} hands each table to its parser (a script mod's loot table events). 1.21.1 parses
 * the loot tables' JSON here, one type at a time; for the loot tables the layer runs that 1.19.2 step ({@link LegacyLootData#applyTables}) around
 * 1.21.1's own parser, so what the hooks do to the JSON is what 1.21.1 parses. 1.20.1's hooks on the same step come first.
 */
@Mixin(ReloadableServerRegistries.class)
public abstract class ReloadableServerRegistriesLegacyTables1192Mixin {
    @WrapOperation(method = "lambda$scheduleElementParse$4", at = @At(value = "INVOKE", target = "Ljava/util/Map;forEach(Ljava/util/function/BiConsumer;)V"),
            require = 0)
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void legacyconnector$legacyTableHooks(Map map, BiConsumer parse, Operation<Void> original, @Local(argsOnly = true) LootDataType<?> type,
            @Local(argsOnly = true) ResourceManager resources, @Local(argsOnly = true) RegistryOps<?> ops) {
        LegacyLootData.parseHooks(type, (Map<Identifier, JsonElement>) map, resources); // 1.20.1's hooks, on every type
        if (type != LootDataType.TABLE) {
            original.call(map, parse);
            return;
        }
        org.kylebeep.legacyconnector.compat.kubejs.old.OldData.loot((Map<Identifier, JsonElement>) map);
        try {
            LegacyLootData.applyTables((Map<Identifier, JsonElement>) map, (BiConsumer<Identifier, JsonElement>) parse, resources,
                    (RegistryOps<JsonElement>) ops);
        } catch (RuntimeException | LinkageError e) {
            // not parsed again: tables the hooks already passed on are registered, a second pass would register them twice
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Loot").warn("Legacy loot table hooks failed part way; tables after the failure are missing", e);
        }
    }
}
