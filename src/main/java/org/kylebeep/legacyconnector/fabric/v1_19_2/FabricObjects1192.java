package org.kylebeep.legacyconnector.fabric.v1_19_2;

import net.fabricmc.fabric.api.event.registry.DynamicRegistryView;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.MapColor;
import org.kylebeep.legacyconnector.fabric.v1_20_1.FabricTransfer;
import org.kylebeep.legacyconnector.fabric.v1_20_1.LegacyFabricItemSettings;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Blocks1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyCreativeModeTab1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyMaterial1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Tabs1192;

/** Item and block settings, sign types, storages and registry events of Fabric API 1.19.2 that were gone or had another shape by 1.20.1. */
public final class FabricObjects1192 {
    private FabricObjects1192() {}

    /** {@code FabricItemSettings.group(group)}. */
    public static LegacyFabricItemSettings group(LegacyFabricItemSettings settings, LegacyCreativeModeTab1192 group) {
        Tabs1192.tab(settings, group);
        return settings;
    }

    /** {@code FabricBlockSettings.of(material)}: 1.20 moved what a material said into the settings. */
    public static FabricBlockSettings of(LegacyMaterial1192 material) {
        return of(material, material.getColor());
    }

    public static FabricBlockSettings of(LegacyMaterial1192 material, DyeColor color) {
        return of(material, color.getMapColor());
    }

    public static FabricBlockSettings of(LegacyMaterial1192 material, MapColor color) {
        FabricBlockSettings settings = FabricBlockSettings.create().mapColor(color);
        Materials1192.setPropertiesMaterial(settings, material);
        return settings;
    }

    /** {@code SignTypeRegistry.registerSignType(id)}: a sign type became a wood type, which is named by the id's text as before. */
    public static WoodType registerSignType(Identifier id) {
        return WoodType.register(Blocks1192.createWoodType(id.toString()));
    }

    public static <T> StorageView<T> exactView(Storage<T> storage, TransactionContext transaction, T resource) {
        return FabricTransfer.exactView(storage, resource);
    }

    /** {@code DynamicRegistrySetupCallback}'s parameter. */
    public static RegistryAccess registries(DynamicRegistryView view) {
        return view.asDynamicRegistryManager();
    }
}
