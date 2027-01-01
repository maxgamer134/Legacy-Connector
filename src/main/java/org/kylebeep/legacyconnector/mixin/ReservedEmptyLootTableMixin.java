package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.world.level.storage.loot.LootDataType;
import org.kylebeep.legacyconnector.core.ReservedLootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A data pack's {@code minecraft:empty} loot table does not stop the world from loading: see {@link ReservedLootTable}. */
@Mixin(ReloadableServerRegistries.class)
public abstract class ReservedEmptyLootTableMixin {
    @WrapOperation(method = "lambda$scheduleElementParse$4", at = @At(value = "INVOKE", target = "Ljava/util/Map;forEach(Ljava/util/function/BiConsumer;)V"),
            require = 0)
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void legacyconnector$reservedTable(Map map, BiConsumer parse, Operation<Void> original, @Local(argsOnly = true) LootDataType<?> type) {
        if (type == LootDataType.TABLE) ReservedLootTable.drop(map);
        original.call(map, parse);
    }
}
