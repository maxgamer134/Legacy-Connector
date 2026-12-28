package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.util.Optional;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.storage.loot.LootTable;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RemovedCalls1201;

/** Item and block settings of Fabric API 1.20.1 whose methods take other types in 1.21.1. */
public final class FabricObjects {
    private FabricObjects() {}

    /** {@code FabricBlockSettings.drops(lootTableId)}: a loot table is named by a registry key now. */
    public static FabricBlockSettings drops(FabricBlockSettings settings, Identifier table) {
        return settings.drops(table == null ? null : ResourceKey.create(Registries.LOOT_TABLE, table));
    }

    /** {@code CustomDamageHandler}'s last argument: what runs when the stack breaks took the entity, which the handler was given already. */
    public static <T> Consumer<T> breakCallback(Runnable onBreak) {
        return entity -> onBreak.run();
    }

    // AbstractBlockSettingsAccessor, Fabric API's own mixin on block properties: four of its methods have other types in 1.21.1

    /** {@code getOffsetter()}: an optional in 1.20.1, null for none now. */
    public static Optional<BlockBehaviour.OffsetFunction> getOffsetter(Object properties) {
        return RemovedCalls1201.offsetFunction((BlockBehaviour.Properties) properties);
    }

    public static void setOffsetter(Object properties, Optional<BlockBehaviour.OffsetFunction> offsetter) {
        RemovedCalls1201.setOffsetFunction((BlockBehaviour.Properties) properties, offsetter);
    }

    /** {@code getLootTableId()}: a registry key now; null when the block's own table is used. */
    public static Identifier getLootTableId(Object properties) {
        ResourceKey<LootTable> table = ((BlockBehaviour.Properties) properties).drops;
        return table == null ? null : table.identifier();
    }

    public static void setLootTableId(Object properties, Identifier table) {
        ((BlockBehaviour.Properties) properties).drops = table == null ? null : ResourceKey.create(Registries.LOOT_TABLE, table);
    }
}
